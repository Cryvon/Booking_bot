package org.example.bookingbot.repository;

import org.example.bookingbot.model.Service;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ServiceRepository extends JpaRepository<Service, Short> {

    /**
     * Find service by name.
     */
    Optional<Service> findByName(String name);
}
