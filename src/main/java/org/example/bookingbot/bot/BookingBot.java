package org.example.bookingbot.bot;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.bookingbot.config.BotConfig;
import org.example.bookingbot.exception.BookingException;
import org.example.bookingbot.model.Service;
import org.example.bookingbot.model.UserSession;
import org.example.bookingbot.service.BookingService;
import org.example.bookingbot.service.UserSessionService;
import org.example.bookingbot.util.KeyboardFactory;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramWebhookBot;
import org.telegram.telegrambots.meta.api.methods.BotApiMethod;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Telegram Bot Handler - processes webhook updates.
 * 
 * KEY IMPROVEMENTS:
 * 1. User state stored in DB (UserSession) instead of memory maps
 * 2. Proper error handling with try-catch
 * 3. Input validation and UX
 * 4. Concurrency-safe booking (handled by BookingService with pessimistic locking)
 * 5. Admin notifications
 * 6. Request/Response logging
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingBot extends TelegramWebhookBot {

    private final BotConfig botConfig;
    private final BookingService bookingService;
    private final UserSessionService sessionService;

    @Override
    public String getBotUsername() {
        return botConfig.getUsername();
    }

    @Override
    public String getBotToken() {
        return botConfig.getToken();
    }

    @Override
    public String getBotPath() {
        return "/webhook";
    }

    /**
     * Main webhook entry point.
     * Processes callbacks and text messages.
     */
    @Override
    public BotApiMethod<?> onWebhookUpdateReceived(Update update) {
        try {
            long startTime = System.currentTimeMillis();
            
            Long chatId = extractChatId(update);
            String text = extractText(update);

            if (chatId == null || text == null) {
                log.warn("Invalid update: could not extract chatId or text");
                return null;
            }

            log.info("Processing update - chatId={}, text={}, updateId={}", 
                chatId, text, update.getUpdateId());

            // Main bot logic
            handle(chatId, text, update);

            long duration = System.currentTimeMillis() - startTime;
            log.debug("Update processed in {}ms", duration);

            return null;

        } catch (Exception e) {
            log.error("Unhandled exception in webhook", e);
            return null;  // Still return null to prevent Telegram retries
        }
    }

    /**
     * Main state machine handler.
     * Flow: /start → NAME → PHONE → SERVICE → DATE → TIME → CONFIRM → DONE
     */
    private void handle(Long chatId, String text, Update update) {
        // Get user session (creates if not exists)
        UserSession session = sessionService.getOrCreateSession(chatId);
        String currentState = session.getState();
        Map<String, Object> stateData = new HashMap<>(session.getStateData());

        try {
            if ("/start".equals(text)) {
                handleStart(chatId);
                return;
            }

            if (currentState == null || currentState.equals("DONE")) {
                sendMessage(chatId, "❌ Session expired. Type /start to begin.");
                return;
            }

            // State machine routing
            switch (currentState) {
                case "NAME" -> handleName(chatId, text, stateData);
                case "PHONE" -> handlePhone(chatId, text, stateData);
                case "SERVICE" -> handleService(chatId, text, stateData);
                case "DATE" -> handleDate(chatId, text, stateData);
                case "TIME" -> handleTime(chatId, text, stateData);
                case "CONFIRM" -> handleConfirm(chatId, text, stateData);
                default -> sendMessage(chatId, "❌ Unknown state: " + currentState);
            }
        } catch (BookingException e) {
            log.warn("Booking error for chatId={}: {}", chatId, e.getMessage());
            sendMessage(chatId, "❌ Error: " + e.getMessage());
            sessionService.clearSession(chatId);
        } catch (Exception e) {
            log.error("Unexpected error in state machine for chatId={}", chatId, e);
            sendMessage(chatId, "❌ Unexpected error. Session cleared.");
            sessionService.clearSession(chatId);
        }
    }

    private void handleStart(Long chatId) {
        log.info("User starting - chatId={}", chatId);
        sessionService.clearSession(chatId);  // Clear old session
        
        Map<String, Object> data = new HashMap<>();
        sessionService.updateState(chatId, "NAME", data);
        
        sendMessage(chatId, "👋 Welcome to Booking Bot!\n\nPlease enter your full name (First and Last):");
    }

    private void handleName(Long chatId, String text, Map<String, Object> stateData) {
        if (text == null || text.trim().length() < 3) {
            sendMessage(chatId, "❌ Name too short. Please provide full name (First and Last):");
            return;
        }

        String[] parts = text.trim().split("\\s+", 2);
        if (parts.length < 2 && text.trim().split("\\s+").length < 2) {
            sendMessage(chatId, "❌ Please provide both first AND last name:");
            return;
        }

        stateData.put("firstName", parts[0]);
        stateData.put("lastName", parts.length > 1 ? parts[1] : parts[0]);
        sessionService.updateState(chatId, "PHONE", stateData);

        sendMessage(chatId, "📱 Enter your phone number (e.g., +998901234567):");
    }

    private void handlePhone(Long chatId, String text, Map<String, Object> stateData) {
        if (!text.matches("^\\+?[0-9]{10,15}$")) {
            sendMessage(chatId, "❌ Invalid phone format. Use +XXXXXXXXXXX:");
            return;
        }

        stateData.put("phone", text);
        sessionService.updateState(chatId, "SERVICE", stateData);

        // Show available services
        List<Service> services = bookingService.getAllServices();
        List<String> serviceNames = services.stream()
            .map(Service::getName)
            .toList();

        if (serviceNames.isEmpty()) {
            sendMessage(chatId, "❌ No services available. Try again later.");
            sessionService.clearSession(chatId);
            return;
        }

        sendMessage(chatId, "💼 Select a service:", serviceNames);
    }

    private void handleService(Long chatId, String text, Map<String, Object> stateData) {
        List<Service> services = bookingService.getAllServices();
        boolean validService = services.stream()
            .anyMatch(s -> s.getName().equalsIgnoreCase(text));

        if (!validService) {
            List<String> serviceNames = services.stream()
                .map(Service::getName)
                .toList();
            sendMessage(chatId, "❌ Invalid service. Choose:", serviceNames);
            return;
        }

        stateData.put("service", text);
        sessionService.updateState(chatId, "DATE", stateData);

        // Show next 7 days
        List<String> dates = generateDateOptions(7);
        sendMessage(chatId, "📅 Select a date:", dates);
    }

    private void handleDate(Long chatId, String text, Map<String, Object> stateData) {
        try {
            LocalDate selectedDate = LocalDate.parse(text);
            LocalDate today = LocalDate.now();

            if (selectedDate.isBefore(today)) {
                sendMessage(chatId, "❌ Cannot book in the past. Select a future date:");
                return;
            }

            stateData.put("date", text);
            sessionService.updateState(chatId, "TIME", stateData);

            // Get free time slots for this date
            String serviceName = (String) stateData.get("service");
            var freeSlots = bookingService.getFreeSlots(selectedDate, serviceName);

            if (freeSlots.isEmpty()) {
                sendMessage(chatId, "❌ No available slots for this date. Try another date:");
                sessionService.updateState(chatId, "DATE", stateData);  // Reset to DATE state
                return;
            }

            List<String> timesStr = freeSlots.stream()
                .map(slot -> slot.getSlotTime().toString())
                .toList();

            sendMessage(chatId, "⏰ Select a time:", timesStr);

        } catch (Exception e) {
            log.warn("Invalid date format for chatId={}: {}", chatId, text);
            sendMessage(chatId, "❌ Invalid date. Use YYYY-MM-DD:");
        }
    }

    private void handleTime(Long chatId, String text, Map<String, Object> stateData) {
        try {
            LocalTime selectedTime = LocalTime.parse(text);
            stateData.put("time", text);
            sessionService.updateState(chatId, "CONFIRM", stateData);

            // Show confirmation
            String firstName = (String) stateData.get("firstName");
            String lastName = (String) stateData.get("lastName");
            String phone = (String) stateData.get("phone");
            String service = (String) stateData.get("service");
            String date = (String) stateData.get("date");
            String time = (String) stateData.get("time");

            String confirmMsg = String.format(
                "✅ Confirm your booking:\n\n" +
                "👤 Name: %s %s\n" +
                "📱 Phone: %s\n" +
                "💼 Service: %s\n" +
                "📅 Date: %s\n" +
                "⏰ Time: %s\n\n" +
                "Reply with 'yes' to confirm or 'cancel' to start over",
                firstName, lastName, phone, service, date, time
            );

            sendMessage(chatId, confirmMsg);

        } catch (Exception e) {
            log.warn("Invalid time format for chatId={}: {}", chatId, text);
            sendMessage(chatId, "❌ Invalid time. Use HH:MM format:");
        }
    }

    private void handleConfirm(Long chatId, String text, Map<String, Object> stateData) {
        if ("yes".equalsIgnoreCase(text)) {
            // Process booking
            String firstName = (String) stateData.get("firstName");
            String lastName = (String) stateData.get("lastName");
            String phone = (String) stateData.get("phone");
            String service = (String) stateData.get("service");
            String dateStr = (String) stateData.get("date");
            String timeStr = (String) stateData.get("time");

            try {
                LocalDate date = LocalDate.parse(dateStr);
                LocalTime time = LocalTime.parse(timeStr);
                
                // Generate idempotency key
                String idempotencyKey = String.format("%d:%s:%s:%s:%s",
                    chatId, System.currentTimeMillis(), service, date, time);

                // CRITICAL: Booking is concurrency-safe via pessimistic locking
                var booking = bookingService.book(
                    chatId, firstName, lastName, phone, service, date, time, idempotencyKey
                );

                log.info("Booking created: id={}, chatId={}", booking.getId(), chatId);

                // Success message
                sendMessage(chatId, 
                    "✅ Booking confirmed!\n\n" +
                    "📌 Booking ID: " + booking.getId() + "\n" +
                    "Thank you for your booking!");

                // Notify admin
                notifyAdmin(booking);

                // Clear session
                sessionService.clearSession(chatId);

            } catch (BookingException e) {
                log.warn("Booking failed: {}", e.getMessage());
                sendMessage(chatId, "❌ Booking failed: " + e.getMessage());
                sessionService.clearSession(chatId);
            }

        } else if ("cancel".equalsIgnoreCase(text)) {
            handleStart(chatId);
        } else {
            sendMessage(chatId, "❌ Please reply with 'yes' to confirm or 'cancel' to start over:");
        }
    }

    private void notifyAdmin(org.example.bookingbot.model.ClientBooking booking) {
        try {
            if (botConfig.getAdminId() == null) {
                log.warn("Admin ID not configured");
                return;
            }

            String notificationMsg = String.format(
                "🔔 New Booking!\n\n" +
                "👤 Name: %s %s\n" +
                "📱 Phone: %s\n" +
                "💼 Service: %s\n" +
                "📅 Date: %s\n" +
                "⏰ Time: %s\n" +
                "📌 ID: %d",
                booking.getFirstName(), booking.getLastName(),
                booking.getPhone(),
                booking.getService().getName(),
                booking.getTimeSlot().getSlotDate(),
                booking.getTimeSlot().getSlotTime(),
                booking.getId()
            );

            sendMessage(botConfig.getAdminId(), notificationMsg);
        } catch (Exception e) {
            log.error("Failed to notify admin", e);
        }
    }

    /**
     * Send message with optional buttons.
     */
    private void sendMessage(Long chatId, String text) {
        sendMessage(chatId, text, null);
    }

    private void sendMessage(Long chatId, String text, List<String> buttons) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId.toString());
        msg.setText(text);

        if (buttons != null && !buttons.isEmpty()) {
            msg.setReplyMarkup(KeyboardFactory.createKeyboard(buttons));
        }

        try {
            execute(msg);
        } catch (TelegramApiException e) {
            log.error("Failed to send message to chatId={}", chatId, e);
        }
    }

    /**
     * Extract chat ID from update.
     */
    private Long extractChatId(Update update) {
        if (update.hasCallbackQuery() && update.getCallbackQuery().getMessage() != null) {
            return update.getCallbackQuery().getMessage().getChatId();
        } else if (update.hasMessage() && update.getMessage() != null) {
            return update.getMessage().getChatId();
        }
        return null;
    }

    /**
     * Extract text from update.
     */
    private String extractText(Update update) {
        if (update.hasCallbackQuery()) {
            return update.getCallbackQuery().getData();
        } else if (update.hasMessage() && update.getMessage().hasText()) {
            return update.getMessage().getText();
        }
        return null;
    }

    /**
     * Generate date options for next N days.
     */
    private List<String> generateDateOptions(int days) {
        LocalDate today = LocalDate.now();
        return java.util.stream.IntStream.range(1, days + 1)
            .mapToObj(i -> today.plusDays(i))
            .map(LocalDate::toString)
            .toList();
    }
}