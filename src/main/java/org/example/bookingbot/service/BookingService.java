package org.example.bookingbot.service;

import org.example.bookingbot.model.ClientBooking;
import org.example.bookingbot.model.TimeSlot;
import org.example.bookingbot.repository.BookingRepository;
import org.example.bookingbot.repository.TimeSlotRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class BookingService {

    private final BookingRepository bookingRepo;
    private final TimeSlotRepository slotRepo;

    public BookingService(BookingRepository b, TimeSlotRepository s) {
        this.bookingRepo = b;
        this.slotRepo = s;
    }

    public List<TimeSlot> getFreeSlots(String date) {
        return slotRepo.findByDateAndBookedFalse(date);
    }

    public void generateSlots(String date) {

        List<String> times = List.of(
                "10:00", "11:00", "12:00",
                "13:00", "14:00", "15:00",
                "16:00", "17:00"
        );

        for (String time : times) {
            boolean exists = slotRepo.existsByDateAndTime(date, time);

            if (!exists) {
                TimeSlot slot = new TimeSlot();
                slot.setDate(date);
                slot.setTime(time);
                slot.setBooked(false);
                slotRepo.save(slot);
            }
        }
    }

    public void book(String username, String fullName, String phone,
                     String service, String date, String time) {

        boolean exists = bookingRepo.existsByDateAndTime(date, time);
        if (exists) throw new RuntimeException("Time already booked");

        ClientBooking b = new ClientBooking();
        b.setClientName(username);
        b.setFullName(fullName);
        b.setPhone(phone);
        b.setService(service);
        b.setDate(date);
        b.setTime(time);

        bookingRepo.save(b);

        TimeSlot slot = slotRepo.findByDateAndTime(date, time);
        slot.setBooked(true);
        slotRepo.save(slot);
    }
}