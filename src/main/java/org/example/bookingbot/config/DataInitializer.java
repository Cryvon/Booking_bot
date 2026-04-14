package org.example.bookingbot.config;

import org.example.bookingbot.model.TimeSlot;
import org.example.bookingbot.repository.TimeSlotRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner init(TimeSlotRepository repo) {
        return args -> {

            if (repo.count() > 0) return;

            for (int h = 9; h < 18; h++) {

                TimeSlot s1 = new TimeSlot();
                s1.setDate("2026-04-15");
                s1.setTime(h + ":00");
                s1.setBooked(false);

                repo.save(s1);
            }
        };
    }
}