package org.example.bookingbot.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;

/**
 * TimeSlot with pessimistic locking support via version field for optimistic locking.
 * 
 * CRITICAL: Booking must use @Lock(LockModeType.PESSIMISTIC_WRITE) when checking availability
 * to prevent race conditions.
 */
@Entity
@Table(name = "time_slot",
    uniqueConstraints = @UniqueConstraint(name = "uk_service_date_time", 
        columnNames = {"service_id", "slot_date", "slot_time"}),
    indexes = {
        @Index(name = "idx_slot_date_service", columnList = "slot_date, service_id"),
        @Index(name = "idx_slot_booked", columnList = "is_booked")
    }
)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TimeSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private Service service;

    @Column(name = "slot_date", nullable = false)
    private LocalDate slotDate;

    @Column(name = "slot_time", nullable = false)
    private LocalTime slotTime;

    @Column(name = "is_booked", nullable = false)
    private Boolean isBooked = false;

    @Column(name = "booked_by_chat_id")
    private Long bookedByChatId;

    @Version  // Optimistic locking on version column
    private Integer version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    /**
     * Mark slot as booked atomically.
     * Used ONLY within a transaction with pessimistic locking.
     */
    public void bookSlot(Long chatId) {
        this.isBooked = true;
        this.bookedByChatId = chatId;
    }

    /**
     * Release booking (for cancellations).
     */
    public void releaseSlot() {
        this.isBooked = false;
        this.bookedByChatId = null;
    }
}