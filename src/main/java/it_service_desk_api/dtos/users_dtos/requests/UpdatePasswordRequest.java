package it_service_desk_api.dtos.users_dtos.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Used by any logged-in account to change its own password; the current one proves it is the owner.
public record UpdatePasswordRequest (
        @NotBlank (message = "Please enter your current password")
        @Size (max = 72, message = "Password must contain at most 72 characters")
        String currentPassword,

        @NotBlank (message = "Please enter a new password")
        @Size (min = 8, max = 72, message = "Password must contain between 8 and 72 characters")
        String newPassword
) {}
