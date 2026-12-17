package it_service_desk_api.controllers;

import it_service_desk_api.dtos.tickets_dtos.requests.AssignTicketRequest;
import it_service_desk_api.dtos.tickets_dtos.requests.NewCommentRequest;
import it_service_desk_api.dtos.tickets_dtos.requests.NewTicketRequest;
import it_service_desk_api.dtos.tickets_dtos.requests.UpdateTicketStatusRequest;
import it_service_desk_api.dtos.tickets_dtos.responses.CommentResponse;
import it_service_desk_api.dtos.tickets_dtos.responses.TicketResponse;
import it_service_desk_api.services.TicketService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Role rules for assign/status live in SecurityConfig; ownership rules live in TicketService.
@RestController
@RequestMapping("/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    } // end of constructor

    // Any authenticated user can open a ticket.
    @PostMapping
    public ResponseEntity<TicketResponse> create(
            @Valid @RequestBody NewTicketRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ticketService.create(request, authentication.getName()));
    } // end of create method

    // Returns the caller's own tickets, or every ticket for technicians and admins.
    @GetMapping
    public List<TicketResponse> list(Authentication authentication) {
        return ticketService.list(authentication.getName());
    } // end of list method

    @GetMapping("/{id}")
    public TicketResponse get(@PathVariable Long id, Authentication authentication) {
        return ticketService.get(id, authentication.getName());
    } // end of get method

    // Technicians and admins assign a ticket; an empty body means "assign to me".
    @PutMapping("/{id}/assign")
    public TicketResponse assign(
            @PathVariable Long id,
            @RequestBody(required = false) AssignTicketRequest request,
            Authentication authentication
    ) {
        Long technicianId = request == null ? null : request.technicianId();
        return ticketService.assign(id, technicianId, authentication.getName());
    } // end of assign method

    // Moves a ticket between OPEN, IN_PROGRESS and CLOSED.
    @PutMapping("/{id}/status")
    public TicketResponse updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateTicketStatusRequest request,
            Authentication authentication
    ) {
        return ticketService.updateStatus(id, request.status(), authentication.getName());
    } // end of updateStatus method

    // Comments are visible to, and can be written by, whoever can see the ticket.
    @GetMapping("/{id}/comments")
    public List<CommentResponse> comments(@PathVariable Long id, Authentication authentication) {
        return ticketService.comments(id, authentication.getName());
    } // end of comments method

    @PostMapping("/{id}/comments")
    public ResponseEntity<CommentResponse> addComment(
            @PathVariable Long id,
            @Valid @RequestBody NewCommentRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ticketService.addComment(id, request.text(), authentication.getName()));
    } // end of addComment method
} // end of class body
