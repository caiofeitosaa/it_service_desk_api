package it_service_desk_api.dtos.users_dtos.requests;

import jakarta.validation.constraints.NotNull;

// Used by admins to disable or re-enable an account.
public record UpdateDisabledRequest (
        @NotNull (message = "Please choose whether the account is disabled")
        Boolean disabled
) {}
