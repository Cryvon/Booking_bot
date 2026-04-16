package org.example.bookingbot.config;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

/**
 * Telegram Bot configuration properties.
 * Loads from environment: TELEGRAM_BOT_TOKEN, TELEGRAM_WEBHOOK_URL, etc.
 */
@Configuration
@ConfigurationProperties(prefix = "telegram.bot")
@Validated
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BotConfig {

    @NotBlank(message = "Telegram bot token is required")
    private String token;

    private String username;

    private Long adminId;
}
