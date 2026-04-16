package org.example.bookingbot.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * Client booking with audit trail and status tracking.
 * 
 * Prevents double-booking via unique(service_id, slot_date, slot_time) constraint.
 */
@Entity
@Table(name = "client_booking",
    indexes = {
        @Index(name = "idx_chat_id", columnList = "chat_id"),
        @Index(name = "idx_created_at", columnList = "created_at"),
        @Index(name = "idx_status_id", columnList = "status_id")
    }
)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClientBooking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "Chat ID cannot be null")
    @Column(nullable = false)
    private Long chatId;

    @Column(length = 255)
    private String telegramUsername;

    @NotBlank(message = "First name cannot be blank")
    @Column(nullable = false, length = 100)
    private String firstName;

    @NotBlank(message = "Last name cannot be blank")
    @Column(nullable = false, length = 100)
    private String lastName;

    @NotBlank(message = "Phone cannot be blank")
    @Pattern(regexp = "^\\+?[0-9]{10,15}$", message = "Invalid phone format")
    @Column(nullable = false, length = 20)
    private String phone;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    private Service service;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "time_slot_id", nullable = false)
    private TimeSlot timeSlot;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "status_id", nullable = false)
    private BookingStatus status;

    /**
     * Idempotency key to prevent duplicate bookings from retries.
     * Format: {chatId}:{timestamp}:{service}:{slotDate}:{slotTime}
     */
    @Column(length = 255, unique = true)
    private String idempotencyKey;

    @Version  // Optimistic locking
    private Integer version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    public void confirm() {
        this.confirmedAt = LocalDateTime.now();
    }

    public void cancel() {
        this.cancelledAt = LocalDateTime.now();
    }

    public String displayName() {
        return firstName + " " + lastName;
    }
}