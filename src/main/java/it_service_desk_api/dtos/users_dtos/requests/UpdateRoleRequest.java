package it_service_desk_api.dtos.users_dtos.requests;

import it_service_desk_api.entities.enums.Roles;
import jakarta.validation.constraints.NotNull;

// Used by admins to promote or demote an existing account.
public record UpdateRoleRequest (
        @NotNull (message = "Please choose a role")
        Roles role
) {}
