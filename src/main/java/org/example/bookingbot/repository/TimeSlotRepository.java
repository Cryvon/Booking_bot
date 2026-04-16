package org.example.bookingbot.repository;

import org.example.bookingbot.model.TimeSlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface TimeSlotRepository extends JpaRepository<TimeSlot, Long> {

    /**
     * Find free slots without locking (safe for read-only queries).
     */
    @Query("""
        SELECT ts FROM TimeSlot ts 
        WHERE ts.slotDate = :date 
        AND ts.service.id = :serviceId
        AND ts.isBooked = false
        ORDER BY ts.slotTime ASC
    """)
    List<TimeSlot> findFreeSlots(@Param("date") LocalDate date, @Param("serviceId") Short serviceId);

    /**
     * Find specific slot WITH PESSIMISTIC LOCK for booking transaction.
     * CRITICAL: Use only when booking to prevent race conditions.
     * 
     * Flow:
     * 1. Call this method to acquire lock
     * 2. Check if isBooked == false
     * 3. If true, mark as booked
     * 4. Save it (within same transaction)
     * 5. Lock automatically released on transaction commit
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT ts FROM TimeSlot ts 
        WHERE ts.slotDate = :date 
        AND ts.slotTime = :time
        AND ts.service.id = :serviceId
    """)
    Optional<TimeSlot> findByDateAndTimeForBooking(
        @Param("date") LocalDate date,
        @Param("time") LocalTime time,
        @Param("serviceId") Short serviceId
    );

    /**
     * Check if a slot is already booked (without lock - fast check).
     */
    @Query("""
        SELECT COUNT(ts) > 0 FROM TimeSlot ts
        WHERE ts.slotDate = :date
        AND ts.slotTime = :time
        AND ts.service.id = :serviceId
        AND ts.isBooked = true
    """)
    boolean isSlotBooked(
        @Param("date") LocalDate date,
        @Param("time") LocalTime time,
        @Param("serviceId") Short serviceId
    );
}