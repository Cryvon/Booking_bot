package org.example.bookingbot.exception;

/**
 * Telegram webhook verification failed.
 */
public class TelegramWebhookException extends RuntimeException {
    
    public TelegramWebhookException(String message) {
        super(message);
    }
}
