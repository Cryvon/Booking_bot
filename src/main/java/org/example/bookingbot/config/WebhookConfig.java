package org.example.bookingbot.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.bookingbot.bot.BookingBot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.telegram.telegrambots.meta.api.methods.updates.DeleteWebhook;
import org.telegram.telegrambots.meta.api.methods.updates.SetWebhook;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

/**
 * Webhook configuration - sets up Telegram webhook for updates.
 * 
 * IMPORTANT: Execute only ONCE on startup, not on every bean creation cycle!
 * Use @Transactional or proper condition checks to prevent duplicate execution.
 */
@Slf4j
@Configuration
@Profile("!test")
@RequiredArgsConstructor
public class WebhookConfig {

    @Value("${telegram.webhook.url}")
    private String webhookUrl;

    @Bean
    public SetWebhook setWebhook(BookingBot bot) throws TelegramApiException {
        log.info("Configuring Telegram webhook: {}", webhookUrl);

        // Validate HTTPS (required by Telegram)
        if (!webhookUrl.startsWith("https://")) {
            log.error("Webhook URL must start with https:// - got: {}", webhookUrl);
            throw new RuntimeException("Webhook URL must use HTTPS");
        }

        try {
            // Delete old webhook first
            bot.execute(new DeleteWebhook());
            log.info("Previous webhook deleted");
        } catch (TelegramApiException e) {
            log.warn("Could not delete previous webhook (may not exist): {}", e.getMessage());
        }

        // Set new webhook
        SetWebhook webhook = SetWebhook.builder()
            .url(webhookUrl)
            .build();

        bot.execute(webhook);
        log.info("Webhook configured successfully: {}", webhookUrl);

        return webhook;
    }
}
