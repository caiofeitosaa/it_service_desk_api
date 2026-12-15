package it_service_desk_api.dtos.tickets_dtos.responses;

import it_service_desk_api.entities.Tickets;
import it_service_desk_api.entities.enums.TicketPriority;
import it_service_desk_api.entities.enums.TicketStatus;

import java.time.LocalDateTime;

// Names are included so clients can show who opened and who handles a ticket without extra lookups.
public record TicketResponse (
        Long id,
        String title,
        String description,
        TicketPriority priority,
        TicketStatus status,
        Long requesterId,
        String requesterName,
        Long technicianId,
        String technicianName,
        LocalDateTime createdDateTime,
        LocalDateTime closedDateTime
) {
    public static TicketResponse response (Tickets ticket) {
        return new TicketResponse(
                ticket.getId(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getPriority(),
                ticket.getStatus(),
                ticket.getRequester().getId(),
                ticket.getRequester().getName(),
                ticket.getTechnician() != null ? ticket.getTechnician().getId() : null,
                ticket.getTechnician() != null ? ticket.getTechnician().getName() : null,
                ticket.getCreatedDateTime(),
                ticket.getClosedDateTime()
        );
    } // end of response method
} // end of record body
