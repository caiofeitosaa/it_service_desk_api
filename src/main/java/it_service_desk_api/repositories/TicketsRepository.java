package it_service_desk_api.repositories;

import it_service_desk_api.entities.Tickets;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketsRepository extends JpaRepository <Tickets, Long> {

    // Lets regular users see only the tickets they opened.
    List<Tickets> findByRequesterId(Long requesterId);

    boolean existsByRequesterId(Long requesterId);

    List<Tickets> findByTechnicianId(Long technicianId);

} // end of interface body
