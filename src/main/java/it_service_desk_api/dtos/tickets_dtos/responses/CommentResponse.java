package it_service_desk_api.dtos.tickets_dtos.responses;

import it_service_desk_api.entities.TicketComments;
import it_service_desk_api.entities.enums.Roles;

import java.time.LocalDateTime;

// The author's role lets clients tell the requester's messages apart from the support team's.
public record CommentResponse (Long id, Long authorId, String authorName, Roles authorRole, String text, LocalDateTime createdDateTime) {

    public static CommentResponse response (TicketComments comment) {
        return new CommentResponse(
                comment.getId(),
                comment.getAuthor().getId(),
                comment.getAuthor().getName(),
                comment.getAuthor().getRole(),
                comment.getText(),
                comment.getCreatedDateTime()
        );
    } // end of response method
} // end of record body
