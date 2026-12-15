package it_service_desk_api.dtos.users_dtos.requests;

import it_service_desk_api.entities.enums.Roles;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Used only by the admin endpoint, so the role can be chosen (USER, TECHNICIAN or ADMIN).
public record NewAdminRequest (
        @NotBlank (message = "Please enter a name")
        String name,

        @NotBlank (message = "Please enter an email")
        @Email (message = "Please enter a valid email")
        String email,

        @NotBlank (message = "Please enter a password")
        @Size (min = 8, max = 72, message = "Password must contain between 8 and 72 characters")
        String password,

        @NotNull (message = "Please choose a role")
        Roles role
) {}
