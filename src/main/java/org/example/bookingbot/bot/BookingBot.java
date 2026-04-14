package org.example.bookingbot.bot;

import jakarta.annotation.PostConstruct;
import org.example.bookingbot.service.BookingService;
import org.example.bookingbot.util.KeyboardFactory;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

import java.util.*;

@Component
public class BookingBot extends TelegramLongPollingBot {

    private final BookingService service;

    private final Long ADMIN_ID = 7300087817L;

    // Новые карты для хранения данных пользователя
    private final Map<Long, String> fullNameMap = new HashMap<>();
    private final Map<Long, String> phoneMap = new HashMap<>();
    private final Map<Long, String> selectedService = new HashMap<>();
    private final Map<Long, String> selectedDate = new HashMap<>();
    private final Map<Long, String> userState = new HashMap<>();

    public BookingBot(BookingService service) {
        this.service = service;
    }

    @PostConstruct
    public void init() {
        try {
            TelegramBotsApi botsApi = new TelegramBotsApi(DefaultBotSession.class);
            botsApi.registerBot(this);
            System.out.println("✅ BOT SUCCESSFULLY STARTED");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public String getBotUsername() {
        return "ezbookingpr_bot";
    }

    @Override
    public String getBotToken() {
        return "8638982920:AAEolLU75PPOuIHjOZcbxKFWUlSBizBbR1s";
    }

    @Override
    public void onUpdateReceived(Update update) {

        if (update.hasCallbackQuery()) {
            Long chatId = update.getCallbackQuery().getMessage().getChatId();
            String text = update.getCallbackQuery().getData();
            handle(chatId, text, update);
            return;
        }

        if (update.hasMessage() && update.getMessage().hasText()) {
            Long chatId = update.getMessage().getChatId();
            String text = update.getMessage().getText();
            handle(chatId, text, update);
        }
    }

    private void handle(Long chatId, String text, Update update) {

        String state = userState.get(chatId);

        // ==================== START ====================
        if (text.equals("/start")) {
            userState.put(chatId, "NAME");
            fullNameMap.remove(chatId);
            phoneMap.remove(chatId);
            selectedService.remove(chatId);
            selectedDate.remove(chatId);

            send(chatId, "Введите ваше имя и фамилию:");
            return;
        }

        // ==================== NAME ====================
        if ("NAME".equals(state)) {
            fullNameMap.put(chatId, text);
            userState.put(chatId, "PHONE");
            send(chatId, "Введите номер телефона (например: +998901234567):");
            return;
        }

        // ==================== PHONE ====================
        if ("PHONE".equals(state)) {
            phoneMap.put(chatId, text);
            userState.put(chatId, "SERVICE");
            send(chatId, "Выберите услугу:", List.of("Haircut", "Massage"));
            return;
        }

        // ==================== SERVICE ====================
        if ("SERVICE".equals(state)) {
            selectedService.put(chatId, text);
            userState.put(chatId, "DATE");
            send(chatId, "Выберите дату:", List.of("2026-04-15", "2026-04-16", "2026-04-17"));
            return;
        }

        // ==================== DATE ====================
        if ("DATE".equals(state)) {
            selectedDate.put(chatId, text);
            userState.put(chatId, "TIME");

            var slots = service.getFreeSlots(text);
            List<String> times = slots.stream().map(s -> s.getTime()).toList();

            if (times.isEmpty()) {
                send(chatId, "На эту дату нет свободных слотов.");
                userState.remove(chatId);
            } else {
                send(chatId, "Выберите время:", times);
            }
            return;
        }

        // ==================== TIME ====================
        if ("TIME".equals(state)) {
            try {
                service.book(
                        getUsername(update),
                        fullNameMap.get(chatId),
                        phoneMap.get(chatId),
                        selectedService.get(chatId),
                        selectedDate.get(chatId),
                        text
                );

                send(chatId, "✅ Вы успешно записаны!");

                send(ADMIN_ID, "🔔 Новая запись!\n" +
                        "👤 Имя: " + fullNameMap.get(chatId) + "\n" +
                        "📞 Телефон: " + phoneMap.get(chatId) + "\n" +
                        "💼 Услуга: " + selectedService.get(chatId) + "\n" +
                        "📅 Дата и время: " + selectedDate.get(chatId) + " " + text);

            } catch (Exception e) {
                send(chatId, "❌ Ошибка: " + e.getMessage());
            }

            // Очистка данных
            clearUserData(chatId);
        }
    }

    private void clearUserData(Long chatId) {
        userState.remove(chatId);
        fullNameMap.remove(chatId);
        phoneMap.remove(chatId);
        selectedService.remove(chatId);
        selectedDate.remove(chatId);
    }

    private String getUsername(Update update) {
        if (update.hasMessage() && update.getMessage().getFrom() != null) {
            return update.getMessage().getFrom().getUserName() != null ?
                    update.getMessage().getFrom().getUserName() : "Без username";
        }
        return "Unknown";
    }

    private void send(Long chatId, String text) {
        send(chatId, text, null);
    }

    private void send(Long chatId, String text, List<String> buttons) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId.toString());
        msg.setText(text);

        if (buttons != null && !buttons.isEmpty()) {
            msg.setReplyMarkup(KeyboardFactory.createKeyboard(buttons));
        }

        try {
            execute(msg);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}