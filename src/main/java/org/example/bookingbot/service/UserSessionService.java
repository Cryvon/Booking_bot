package org.example.bookingbot.service;

import org.example.bookingbot.model.UserSession;
import org.example.bookingbot.repository.UserSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * User Session Service - manages conversation state per user.
 * Replaces in-memory HashMap with persistent, scalable solution.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserSessionService {

    private final UserSessionRepository sessionRepo;

    /**
     * Get or create user session.
     */
    public UserSession getOrCreateSession(Long chatId) {
        Optional<UserSession> existing = sessionRepo.findByChatId(chatId);
        
        if (existing.isPresent()) {
            UserSession session = existing.get();
            if (session.isExpired()) {
                sessionRepo.delete(session);
                return createNewSession(chatId);
            }
            session.extend();  // Reset inactivity timer
            return sessionRepo.save(session);
        }
        
        return createNewSession(chatId);
    }

    /**
     * Create new session with initial state = NAME.
     */
    private UserSession createNewSession(Long chatId) {
        UserSession session = UserSession.builder()
            .chatId(chatId)
            .state("NAME")
            .stateData(Map.of())
            .expiresAt(LocalDateTime.now().plusMinutes(30))  // 30-min inactivity timeout
            .build();
        return sessionRepo.save(session);
    }

    /**
     * Update session state and data.
     */
    @Transactional
    public UserSession updateState(Long chatId, String newState, Map<String, Object> stateData) {
        UserSession session = getOrCreateSession(chatId);
        session.setState(newState);
        session.setStateData(stateData);
        session.extend();
        return sessionRepo.save(session);
    }

    /**
     * Get session state data.
     */
    public Map<String, Object> getStateData(Long chatId) {
        Optional<UserSession> session = sessionRepo.findByChatId(chatId);
        return session.map(UserSession::getStateData).orElse(Map.of());
    }

    /**
     * Clear session (on booking complete).
     */
    public void clearSession(Long chatId) {
        sessionRepo.findByChatId(chatId).ifPresent(sessionRepo::delete);
        log.info("Session cleared for chatId={}", chatId);
    }

    /**
     * Cleanup expired sessions (scheduled task).
     */
    @Transactional
    public void cleanupExpiredSessions() {
        sessionRepo.deleteExpiredSessions(LocalDateTime.now());
        log.info("Expired sessions cleaned up");
    }
}
