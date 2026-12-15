package it_service_desk_api.controllers;

import it_service_desk_api.dtos.users_dtos.requests.UpdateNameRequest;
import it_service_desk_api.dtos.users_dtos.responses.UserResponse;
import it_service_desk_api.services.AuthService;
import jakarta.validation.Valid;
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

    public UserController(AuthService authService) {
        this.authService = authService;
    } // end of constructor

    @PutMapping
    public UserResponse changeName(@Valid @RequestBody UpdateNameRequest request, Authentication authentication) {
        return authService.changeName(authentication.getName(), request.name());
    } // end of changeName method
} // end of class body
