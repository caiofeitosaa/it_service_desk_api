package it_service_desk_api.controllers;

import it_service_desk_api.dtos.users_dtos.requests.UpdateNameRequest;
import it_service_desk_api.dtos.users_dtos.requests.UpdatePasswordRequest;
import it_service_desk_api.dtos.users_dtos.responses.UserResponse;
import it_service_desk_api.services.AuthRateLimiter;
import it_service_desk_api.services.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Routes for the logged-in account itself, open to every role.
@RestController
@RequestMapping("/users/me")
public class UserController {

    private final AuthService authService;
    private final AuthRateLimiter authRateLimiter;

    public UserController(AuthService authService, AuthRateLimiter authRateLimiter) {
        this.authService = authService;
        this.authRateLimiter = authRateLimiter;
    } // end of constructor

    @PutMapping
    public UserResponse changeName(@Valid @RequestBody UpdateNameRequest request, Authentication authentication) {
        return authService.changeName(authentication.getName(), request.name());
    } // end of changeName method

    // Guessing the current password here counts against the same per-address budget as login.
    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody UpdatePasswordRequest request,
            Authentication authentication,
            HttpServletRequest servletRequest
    ) {
        authRateLimiter.checkLoginAttempt(servletRequest.getRemoteAddr());
        authService.changePassword(authentication.getName(), request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent().build();
    } // end of changePassword method
} // end of class body
