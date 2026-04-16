package org.example.bookingbot.repository;

import org.example.bookingbot.model.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BookingStatusRepository extends JpaRepository<BookingStatus, Short> {
    Optional<BookingStatus> findByStatusName(String statusName);
}
