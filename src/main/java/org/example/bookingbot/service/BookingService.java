package org.example.bookingbot.service;

import org.example.bookingbot.exception.BookingException;
import org.example.bookingbot.model.BookingStatus;
import org.example.bookingbot.model.ClientBooking;
import org.example.bookingbot.model.Service;
import org.example.bookingbot.model.TimeSlot;
import org.example.bookingbot.repository.BookingRepository;
import org.example.bookingbot.repository.BookingStatusRepository;
import org.example.bookingbot.repository.TimeSlotRepository;
import org.example.bookingbot.repository.ServiceRepository;
import org.example.bookingbot.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Booking Service with CONCURRENCY-SAFE slot booking using pessimistic locking.
 * 
 * KEY PRINCIPLES:
 * 1. Slot booking is protected by DB-level pessimistic lock (PESSIMISTIC_WRITE)
 * 2. Prevents race conditions through proper transaction isolation
 * 3. User state moved from memory to persistent DB (UserSession)
 * 4. Idempotent bookings via idempotency keys
 */
@Slf4j
@org.springframework.stereotype.Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepo;
    private final TimeSlotRepository slotRepo;
    private final ServiceRepository serviceRepo;
    private final UserSessionRepository sessionRepo;
    private final BookingStatusRepository bookingStatusRepository;

    /**
     * Get free time slots for given date and service.
     * Safe for concurrent reads (no lock needed).
     */
    public List<TimeSlot> getFreeSlots(LocalDate date, String serviceName) {
        log.info("Fetching free slots for date={}, service={}", date, serviceName);
        
        Service service = serviceRepo.findByName(serviceName)
            .orElseThrow(() -> new BookingException("Service not found: " + serviceName));

        return slotRepo.findFreeSlots(date, service.getId());
    }

    /**
     * CORE BOOKING METHOD - CONCURRENCY SAFE
     * 
     * Uses PESSIMISTIC_WRITE lock to prevent double-booking.
     * 
     * Transaction flow:
     * 1. Find TimeSlot WITH PESSIMISTIC_WRITE lock (blocks other threads)
     * 2. Check if already booked (double-check locking pattern)
     * 3. If free, create ClientBooking record
     * 4. Mark slot as booked
     * 5. Clear user session
     * 6. On commit: lock released, DB changes persisted
     * 
     * If another thread has the lock, this thread WAITS.
     * First thread to get lock wins; second thread sees "already booked".
     */
    @Transactional(rollbackFor = BookingException.class)
    public ClientBooking book(Long chatId, String firstName, String lastName, String phone,
                               String serviceName, LocalDate date, LocalTime time,
                               String idempotencyKey) {

        log.info("Booking request: chatId={}, service={}, date={}, time={}", 
            chatId, serviceName, date, time);

        // 1. Check idempotency (prevent duplicate bookings from retries)
        var existingBooking = bookingRepo.findByIdempotencyKey(idempotencyKey);
        if (existingBooking.isPresent()) {
            log.info("Idempotent booking found: {}", idempotencyKey);
            return existingBooking.get();
        }

        // 2. Validate input
        if (firstName == null || firstName.isBlank()) {
            throw new BookingException("First name required");
        }
        if (!phone.matches("^\\+?[0-9]{10,15}$")) {
            throw new BookingException("Invalid phone format");
        }

        // 3. Get service
        Service service = serviceRepo.findByName(serviceName)
            .orElseThrow(() -> new BookingException("Service not found: " + serviceName));

        // ============ CRITICAL SECTION ============
        // PESSIMISTIC LOCK prevents race condition here
        TimeSlot slot = slotRepo.findByDateAndTimeForBooking(date, time, service.getId())
            .orElseThrow(() -> new BookingException("Time slot not found"));

        // Double-check: slot might have been booked by another thread that was waiting
        if (Boolean.TRUE.equals(slot.getIsBooked())) {
            log.warn("Slot already booked (after acquiring lock): {}", slot.getId());
            throw new BookingException("This time slot was just booked by another user");
        }

        // 4. Check user doesn't already have booking for same slot
        if (bookingRepo.userAlreadyBookedSlot(chatId, slot.getId())) {
            throw new BookingException("You already have a booking for this time");
        }

        // 5. Create booking
        BookingStatus pendingStatus = bookingStatusRepository.findByStatusName(BookingStatus.PENDING)
            .orElseThrow(() -> new BookingException("Booking status PENDING not configured"));

        ClientBooking booking = ClientBooking.builder()
            .chatId(chatId)
            .firstName(firstName)
            .lastName(lastName)
            .phone(phone)
            .service(service)
            .timeSlot(slot)
            .status(pendingStatus)
            .idempotencyKey(idempotencyKey)
            .build();

        // 6. Mark slot as booked and save (within same transaction/lock)
        slot.bookSlot(chatId);
        slotRepo.save(slot);

        // 7. Save booking
        booking = bookingRepo.save(booking);
        log.info("Booking created successfully: bookingId={}, chatId={}", booking.getId(), chatId);

        // 8. Clear user session
        sessionRepo.deleteByChatId(chatId);

        return booking;
        // ============ LOCK AUTOMATICALLY RELEASED ON COMMIT ============
    }

    /**
     * Cancel a booking and free the time slot.
     */
    @Transactional
    public void cancelBooking(Long bookingId) {
        log.info("Cancelling booking: {}", bookingId);

        ClientBooking booking = bookingRepo.findById(bookingId)
            .orElseThrow(() -> new BookingException("Booking not found"));

        // Release the slot
        TimeSlot slot = booking.getTimeSlot();
        slot.releaseSlot();
        slotRepo.save(slot);

        // Mark booking as cancelled
        booking.cancel();
        bookingRepo.save(booking);

        log.info("Booking cancelled: {}, slot released", bookingId);
    }

    /**
     * Get user's bookings (for notifications or history).
     */
    public List<ClientBooking> getUserBookings(Long chatId) {
        return bookingRepo.findByChatId(chatId);
    }

    /**
     * Get pending bookings (for admin dashboard).
     */
    public List<ClientBooking> getPendingBookings() {
        return bookingRepo.findPendingBookings();
    }

    /**
     * Get available services.
     */
    public List<Service> getAllServices() {
        return serviceRepo.findAll();
    }

    /**
     * Check slot availability (fast, no lock).
     */
    public boolean isSlotAvailable(LocalDate date, LocalTime time, String serviceName) {
        Service service = serviceRepo.findByName(serviceName)
            .orElse(null);
        if (service == null) return false;
        
        return !slotRepo.isSlotBooked(date, time, service.getId());
    }
}