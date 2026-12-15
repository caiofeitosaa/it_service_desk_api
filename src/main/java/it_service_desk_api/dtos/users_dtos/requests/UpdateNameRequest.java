package it_service_desk_api.dtos.users_dtos.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Used by any logged-in account to change its own display name.
public record UpdateNameRequest (
        @NotBlank (message = "Please enter your name")
        @Size (max = 255, message = "Name must not exceed 255 characters")
        String name
) {}
