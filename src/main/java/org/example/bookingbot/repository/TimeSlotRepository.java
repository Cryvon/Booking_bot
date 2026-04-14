package org.example.bookingbot.repository;

import org.example.bookingbot.model.TimeSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TimeSlotRepository extends JpaRepository<TimeSlot, Long> {

    List<TimeSlot> findByDateAndBookedFalse(String date);

    boolean existsByDateAndTime(String date, String time);

    TimeSlot findByDateAndTime(String date, String time);
}