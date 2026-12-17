package it_service_desk_api.repositories;

import it_service_desk_api.entities.TicketComments;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketCommentsRepository extends JpaRepository <TicketComments, Long> {

    List<TicketComments> findByTicketIdOrderByIdAsc(Long ticketId);

    boolean existsByAuthorId(Long authorId);

} // end of interface body
