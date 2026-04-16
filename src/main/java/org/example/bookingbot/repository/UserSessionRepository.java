package org.example.bookingbot.repository;

import org.example.bookingbot.model.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface UserSessionRepository extends JpaRepository<UserSession, Long> {

    /**
     * Find user session by chat ID.
     */
    Optional<UserSession> findByChatId(Long chatId);

    void deleteByChatId(Long chatId);

    /**
     * Delete expired sessions (cleanup).
     */
    @Modifying
    @Query("DELETE FROM UserSession us WHERE us.expiresAt < :now")
    void deleteExpiredSessions(@Param("now") LocalDateTime now);
}
