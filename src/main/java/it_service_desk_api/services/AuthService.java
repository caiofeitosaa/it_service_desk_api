package it_service_desk_api.services;

import it_service_desk_api.dtos.users_dtos.requests.LoginRequest;
import it_service_desk_api.dtos.users_dtos.requests.NewAdminRequest;
import it_service_desk_api.dtos.users_dtos.requests.NewUserRequest;
import it_service_desk_api.dtos.users_dtos.responses.AuthResponse;
import it_service_desk_api.dtos.users_dtos.responses.UserResponse;
import it_service_desk_api.entities.Users;
import it_service_desk_api.entities.enums.Roles;
import it_service_desk_api.entities.enums.TicketStatus;
import it_service_desk_api.repositories.TicketCommentsRepository;
import it_service_desk_api.repositories.TicketsRepository;
import it_service_desk_api.repositories.UsersRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;

@Service
public class AuthService {

    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    private final UsersRepository usersRepository;
    private final TicketsRepository ticketsRepository;
    private final TicketCommentsRepository commentsRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtEncoder jwtEncoder;
    private final long tokenExpirationSeconds;

    public AuthService(
            UsersRepository usersRepository,
            TicketsRepository ticketsRepository,
            TicketCommentsRepository commentsRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtEncoder jwtEncoder,
            @Value("${api.security.token.expiration-seconds}") long tokenExpirationSeconds
    ) {
        this.usersRepository = usersRepository;
        this.ticketsRepository = ticketsRepository;
        this.commentsRepository = commentsRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtEncoder = jwtEncoder;
        this.tokenExpirationSeconds = tokenExpirationSeconds;
    } // end of constructor

    // Public registration always assigns USER and persists only the BCrypt hash.
    public UserResponse register(NewUserRequest request) {
        return createUser(request.name(), request.email(), request.password(), Roles.USER);
    } // end of register method

    // Admin-only path: same checks as public registration, but the admin chooses the role.
    public UserResponse registerWithRole(NewAdminRequest request) {
        return createUser(request.name(), request.email(), request.password(), request.role());
    } // end of registerWithRole method

    // Admins promote or demote users. Changing your own role is blocked, so the acting admin always remains one.
    // shortcut: two admins demoting each other at the same instant could leave none; add a DB-level check if that matters.
    public UserResponse changeRole(Long userId, Roles role, String actorEmail) {
        Users user = findUser(userId);

        if (user.getEmail().equals(actorEmail)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Admins cannot change their own role");
        }

        user.setRole(role);
        return UserResponse.response(usersRepository.save(user));
    } // end of changeRole method

    // Admins delete accounts. Tickets an account opened and comments it wrote are history, so deleting it is
    // refused rather than erasing them (disable it instead); tickets assigned to it go back to the queue.
    @Transactional
    public void deleteUser(Long userId, String actorEmail) {
        Users user = findUser(userId);

        if (user.getEmail().equals(actorEmail)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Admins cannot delete their own account");
        }
        if (ticketsRepository.existsByRequesterId(userId) || commentsRepository.existsByAuthorId(userId)) {
            throw historyConflict(null);
        }

        releaseAssignedTickets(userId);

        try {
            usersRepository.delete(user);
            usersRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            // The user opened a ticket or commented between the check above and the delete.
            throw historyConflict(exception);
        }
    } // end of deleteUser method

    // Admins disable an account to cut its access while keeping its history; it can be re-enabled later.
    @Transactional
    public UserResponse setDisabled(Long userId, boolean disabled, String actorEmail) {
        Users user = findUser(userId);

        if (user.getEmail().equals(actorEmail)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Admins cannot disable their own account");
        }
        if (disabled) {
            releaseAssignedTickets(userId);
        }

        user.setDisabled(disabled);
        return UserResponse.response(usersRepository.save(user));
    } // end of setDisabled method

    // Every role can rename itself; tickets show the new name because they reference the account.
    public UserResponse changeName(String email, String name) {
        Users user = currentUser(email);
        user.setName(name.trim());
        return UserResponse.response(usersRepository.save(user));
    } // end of changeName method

    // Every role can change its own password after proving it knows the current one.
    // shortcut: tokens issued before the change stay valid until they expire (1 hour); store a
    // "password changed at" time and reject older tokens if that window matters.
    public void changePassword(String email, String currentPassword, String newPassword) {
        Users user = currentUser(email);

        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must not exceed 72 UTF-8 bytes");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        usersRepository.save(user);
    } // end of changePassword method

    // Tickets held by an account that leaves are unassigned, and the in-progress ones go back to OPEN.
    private void releaseAssignedTickets(Long userId) {
        ticketsRepository.findByTechnicianId(userId).forEach(ticket -> {
            ticket.setTechnician(null);
            if (ticket.getStatus() == TicketStatus.IN_PROGRESS) {
                ticket.setStatus(TicketStatus.OPEN);
            }
        });
    } // end of releaseAssignedTickets method

    private static ResponseStatusException historyConflict(Exception cause) {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "User has ticket history and cannot be deleted; disable the account instead", cause);
    } // end of historyConflict method

    private Users currentUser(String email) {
        return usersRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User no longer exists"));
    } // end of currentUser method

    private Users findUser(Long userId) {
        return usersRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    } // end of findUser method

    private UserResponse createUser(String name, String rawEmail, String password, Roles role) {
        String email = normalizeEmail(rawEmail);

        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must not exceed 72 UTF-8 bytes");
        }

        if (usersRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }

        Users user = new Users(name.trim(), email, passwordEncoder.encode(password), role);

        try {
            return UserResponse.response(usersRepository.save(user));
        } catch (DataIntegrityViolationException exception) {
            // The database UNIQUE constraint also blocks duplicates from simultaneous requests.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered", exception);
        }
    } // end of createUser method

    // Login validates the credentials, then issues a signed token with the user's role.
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());

        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.password())
            );
        } catch (AuthenticationException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        Users user = usersRepository.findByEmail(email)
                .orElseThrow(() -> new AuthenticationServiceException("Authenticated user was not found"));

        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plusSeconds(tokenExpirationSeconds);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("it_service_desk_api")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .subject(user.getEmail())
                .claim("role", user.getRole().name())
                .build();

        String accessToken = jwtEncoder.encode(
                JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).build(),
                        claims
                )
        ).getTokenValue();

        return new AuthResponse(
                "Bearer",
                accessToken,
                tokenExpirationSeconds,
                UserResponse.response(user)
        );
    } // end of login method

    // Normalizing email addresses keeps registration and login lookups consistent.
    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    } // end of normalizeEmail method
} // end of class body
