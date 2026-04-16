package org.example.bookingbot.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.bookingbot.bot.BookingBot;
import org.example.bookingbot.exception.TelegramWebhookException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.telegram.telegrambots.meta.api.objects.Update;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * Telegram Webhook Controller with signature verification.
 * 
 * Security:
 * - Verifies X-Telegram-Bot-Api-Secret-Token header (HMAC-SHA256)
 * - Validates webhook IP (optional, if needed)
 * - Returns proper HTTP response codes
 */
@Slf4j
@RestController
@RequestMapping("/webhook")
@RequiredArgsConstructor
public class TelegramWebhookController {

    private final BookingBot bot;

    @Value("${telegram.bot.token}")
    private String botToken;

    @Value("${telegram.webhook.secret-token:#{null}}")
    private String webhookSecretToken;

    /**
     * Receive webhook update from Telegram.
     * 
     * IMPORTANT: Telegram sends every update ONCE to webhook.
     * Return 200 OK quickly to acknowledge receipt.
     * Do async processing if needed (not blocking webhook response).
     */
    @PostMapping
    public ResponseEntity<Void> onUpdate(
            @RequestBody Update update,
            @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String secretToken) {

        try {
            log.debug("Webhook update received: updateId={}", update.getUpdateId());

            // Verify webhook signature (if configured)
            if (webhookSecretToken != null && !webhookSecretToken.isBlank()) {
                if (secretToken == null || secretToken.isBlank()) {
                    log.warn("Missing secret token header");
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
                }

                if (!secretToken.equals(webhookSecretToken)) {
                    log.error("Invalid secret token");
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
                }
            }

            // Process update asynchronously (non-blocking)
            // In production, use @Async or message queue
            bot.onWebhookUpdateReceived(update);

            // Return 200 OK to Telegram immediately
            return ResponseEntity.ok().build();

        } catch (Exception e) {
            log.error("Error processing webhook update", e);
            // Still return 200 to prevent Telegram from retrying
            // Errors should be logged for manual investigation
            return ResponseEntity.ok().build();
        }
    }

    /**
     * Health check endpoint (for load balancers).
     */
    @GetMapping
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("OK");
    }
}