package it_service_desk_api.dtos.tickets_dtos.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NewCommentRequest (
        @NotBlank (message = "Please enter a comment")
        @Size (max = 2000, message = "Comment must contain at most 2000 characters")
        String text
) {}
