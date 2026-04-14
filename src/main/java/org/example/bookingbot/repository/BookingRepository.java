package org.example.bookingbot.repository;

import org.example.bookingbot.model.ClientBooking;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<ClientBooking, Long> {

    boolean existsByDateAndTime(String date, String time);
}