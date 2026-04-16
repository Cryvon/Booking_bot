package org.example.bookingbot.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.bookingbot.model.Service;
import org.example.bookingbot.model.TimeSlot;
import org.example.bookingbot.repository.ServiceRepository;
import org.example.bookingbot.repository.TimeSlotRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class DataInitializer {

    private final TimeSlotRepository timeSlotRepository;
    private final ServiceRepository serviceRepository;

    @Bean
    CommandLineRunner init() {
        return args -> {
            if (timeSlotRepository.count() > 0) {
                return;
            }

            List<Service> services = serviceRepository.findAll();
            if (services.isEmpty()) {
                log.warn("Skipping slot initialization: no services found");
                return;
            }

            LocalDate start = LocalDate.now();
            List<TimeSlot> slots = new ArrayList<>();
            for (Service service : services) {
                for (int day = 1; day <= 7; day++) {
                    LocalDate date = start.plusDays(day);
                    for (int hour = 9; hour < 18; hour++) {
                        slots.add(TimeSlot.builder()
                            .service(service)
                            .slotDate(date)
                            .slotTime(LocalTime.of(hour, 0))
                            .isBooked(false)
                            .build());
                    }
                }
            }
            timeSlotRepository.saveAll(slots);
            log.info("Initialized {} time slots", slots.size());
        };
    }
}