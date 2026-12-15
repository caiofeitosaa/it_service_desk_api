package it_service_desk_api.dtos.tickets_dtos.requests;

import it_service_desk_api.entities.enums.TicketStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateTicketStatusRequest (
        @NotNull (message = "Please choose a status")
        TicketStatus status
) {}
