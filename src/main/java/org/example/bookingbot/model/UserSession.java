package org.example.bookingbot.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * User session state - stores conversation state per user.
 * Replaces in-memory HashMap with persistent, scalable solution.
 * 
 * States: NAME → PHONE → SERVICE → DATE → TIME → CONFIRM → DONE
 */
@Entity
@Table(name = "user_session",
    uniqueConstraints = @UniqueConstraint(columnNames = "chat_id"),
    indexes = @Index(name = "idx_expires_at", columnList = "expires_at")
)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long chatId;

    /**
     * Current conversation state machine state.
     * Values: NAME, PHONE, SERVICE, DATE, TIME, CONFIRM, DONE
     */
    @Column(nullable = false, length = 50)
    private String state;

    /**
     * Partial form data as JSON.
     * Example: {"firstName": "Ahmed", "phone": "+998901234567"}
     */
    @Column
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> stateData;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    /**
     * Check if session has expired.
     */
    public boolean isExpired() {
        return LocalDateTime.now().isAfter(expiresAt);
    }

    /**
     * Extend session by 30 minutes.
     */
    public void extend() {
        this.expiresAt = LocalDateTime.now().plusMinutes(30);
    }
}
