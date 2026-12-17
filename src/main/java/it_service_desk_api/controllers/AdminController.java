package it_service_desk_api.controllers;

import it_service_desk_api.dtos.users_dtos.requests.NewAdminRequest;
import it_service_desk_api.dtos.users_dtos.requests.UpdateDisabledRequest;
import it_service_desk_api.dtos.users_dtos.requests.UpdateRoleRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import it_service_desk_api.dtos.users_dtos.responses.UserResponse;
import it_service_desk_api.repositories.UsersRepository;
import it_service_desk_api.services.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Every /admin route requires the ADMIN role (enforced in SecurityConfig).
@RestController
@RequestMapping("/admin/users")
public class AdminController {

    private final AuthService authService;
    private final UsersRepository usersRepository;

    public AdminController(AuthService authService, UsersRepository usersRepository) {
        this.authService = authService;
        this.usersRepository = usersRepository;
    } // end of constructor

    // Creates a user with any role, which is the only way to create technicians and admins.
    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody NewAdminRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.registerWithRole(request));
    } // end of create method

    @GetMapping
    public List<UserResponse> list() {
        return usersRepository.findAll().stream().map(UserResponse::response).toList();
    } // end of list method

    // Promotes or demotes an existing account, for example turning a USER into a TECHNICIAN.
    @PutMapping("/{id}/role")
    public UserResponse changeRole(
            @PathVariable Long id,
            @Valid @RequestBody UpdateRoleRequest request,
            Authentication authentication
    ) {
        return authService.changeRole(id, request.role(), authentication.getName());
    } // end of changeRole method

    // Disables or re-enables another account; a disabled account cannot log in or use its tokens.
    @PutMapping("/{id}/disabled")
    public UserResponse setDisabled(
            @PathVariable Long id,
            @Valid @RequestBody UpdateDisabledRequest request,
            Authentication authentication
    ) {
        return authService.setDisabled(id, request.disabled(), authentication.getName());
    } // end of setDisabled method

    // Deletes another account; see AuthService.deleteUser for what happens to its tickets.
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication authentication) {
        authService.deleteUser(id, authentication.getName());
        return ResponseEntity.noContent().build();
    } // end of delete method
} // end of class body
