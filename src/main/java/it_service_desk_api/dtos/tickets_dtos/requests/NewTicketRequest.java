package it_service_desk_api.dtos.tickets_dtos.requests;

import it_service_desk_api.entities.enums.TicketPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record NewTicketRequest (
        // shortcut: 255 matches the default VARCHAR column size; raise both together if longer text is needed.
        @NotBlank (message = "Please enter a title")
        @Size (max = 255, message = "Title must contain at most 255 characters")
        String title,

        @NotBlank (message = "Please enter a description")
        @Size (max = 255, message = "Description must contain at most 255 characters")
        String description,

        @NotNull (message = "Please choose a priority")
        TicketPriority priority
) {
    // The requester, status, and technician are managed by the server, not supplied by the client.
}
