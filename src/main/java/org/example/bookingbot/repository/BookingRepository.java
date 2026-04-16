package org.example.bookingbot.repository;

import org.example.bookingbot.model.ClientBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<ClientBooking, Long> {

    /**
     * Find user's bookings (for admin or user notifications).
     */
    @Query("SELECT cb FROM ClientBooking cb WHERE cb.chatId = :chatId ORDER BY cb.createdAt DESC")
    List<ClientBooking> findByChatId(@Param("chatId") Long chatId);

    /**
     * Find pending bookings for admin dashboard.
     */
    @Query("""
        SELECT cb FROM ClientBooking cb 
        WHERE cb.status.statusName = 'PENDING'
        ORDER BY cb.createdAt DESC
    """)
    List<ClientBooking> findPendingBookings();

    /**
     * Check if user already has a booking for same slot (prevent duplicates).
     */
    @Query("""
        SELECT COUNT(cb) > 0 FROM ClientBooking cb
        WHERE cb.chatId = :chatId
        AND cb.timeSlot.id = :slotId
        AND cb.status.statusName != 'CANCELLED'
    """)
    boolean userAlreadyBookedSlot(@Param("chatId") Long chatId, @Param("slotId") Long slotId);

    /**
     * Find booking by idempotency key (prevent duplicates from retry).
     */
    @Query("SELECT cb FROM ClientBooking cb WHERE cb.idempotencyKey = :key")
    Optional<ClientBooking> findByIdempotencyKey(@Param("key") String key);

    /**
     * Find all cancelled bookings after a certain time (for cleanup).
     */
    @Query("""
        SELECT cb FROM ClientBooking cb
        WHERE cb.cancelledAt IS NOT NULL
        AND cb.cancelledAt < :before
    """)
    List<ClientBooking> findOldCancelledBookings(@Param("before") LocalDateTime before);
}