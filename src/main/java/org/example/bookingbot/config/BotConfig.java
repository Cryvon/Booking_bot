package org.example.bookingbot.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

@Configuration
@ConfigurationProperties(prefix = "bot")
@Validated
public class BotConfig {

    @NotBlank(message = "Токен бота не может быть пустым!")
    private String token;

    @NotBlank(message = "Имя пользователя бота не может быть пустым!")
    private String username;

    @Positive(message = "ID администратора должен быть положительным числом!")
    private Long adminId;

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public Long getAdminId() { return adminId; }
    public void setAdminId(Long adminId) { this.adminId = adminId; }
}