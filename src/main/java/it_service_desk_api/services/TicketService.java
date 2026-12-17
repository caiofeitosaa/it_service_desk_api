package it_service_desk_api.services;

import it_service_desk_api.dtos.tickets_dtos.requests.NewTicketRequest;
import it_service_desk_api.dtos.tickets_dtos.responses.CommentResponse;
import it_service_desk_api.dtos.tickets_dtos.responses.TicketResponse;
import it_service_desk_api.entities.TicketComments;
import it_service_desk_api.entities.Tickets;
import it_service_desk_api.entities.Users;
import it_service_desk_api.entities.enums.Roles;
import it_service_desk_api.entities.enums.TicketStatus;
import it_service_desk_api.repositories.TicketCommentsRepository;
import it_service_desk_api.repositories.TicketsRepository;
import it_service_desk_api.repositories.UsersRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class TicketService {

    private final TicketsRepository ticketsRepository;
    private final UsersRepository usersRepository;
    private final TicketCommentsRepository commentsRepository;

    public TicketService(
            TicketsRepository ticketsRepository,
            UsersRepository usersRepository,
            TicketCommentsRepository commentsRepository
    ) {
        this.ticketsRepository = ticketsRepository;
        this.usersRepository = usersRepository;
        this.commentsRepository = commentsRepository;
    } // end of constructor

    // The requester comes from the token, and every new ticket starts OPEN and unassigned.
    public TicketResponse create(NewTicketRequest request, String email) {
        Users requester = currentUser(email);
        Tickets ticket = new Tickets(
                request.title().trim(),
                request.description().trim(),
                request.priority(),
                TicketStatus.OPEN,
                requester,
                null,
                LocalDateTime.now(),
                null
        );
        return TicketResponse.response(ticketsRepository.save(ticket));
    } // end of create method

    // Regular users only see their own tickets; technicians and admins see the whole queue.
    public List<TicketResponse> list(String email) {
        Users user = currentUser(email);
        List<Tickets> tickets = user.getRole() == Roles.USER
                ? ticketsRepository.findByRequesterId(user.getId())
                : ticketsRepository.findAll();
        return tickets.stream().map(TicketResponse::response).toList();
    } // end of list method

    public TicketResponse get(Long id, String email) {
        return TicketResponse.response(visibleTicket(id, currentUser(email)));
    } // end of get method

    public List<CommentResponse> comments(Long id, String email) {
        Tickets ticket = visibleTicket(id, currentUser(email));
        return commentsRepository.findByTicketIdOrderByIdAsc(ticket.getId()).stream()
                .map(CommentResponse::response).toList();
    } // end of comments method

    // The requester and the support team talk on the ticket; closed tickets can still be commented on.
    public CommentResponse addComment(Long id, String text, String email) {
        Users author = currentUser(email);
        Tickets ticket = visibleTicket(id, author);
        return CommentResponse.response(
                commentsRepository.save(new TicketComments(ticket, author, text.trim(), LocalDateTime.now())));
    } // end of addComment method

    // Regular users only reach their own tickets. A 404 (not 403) keeps them from discovering which ids exist.
    private Tickets visibleTicket(Long id, Users user) {
        Tickets ticket = findTicket(id);
        if (user.getRole() == Roles.USER && !ticket.getRequester().getId().equals(user.getId())) {
            throw notFound();
        }
        return ticket;
    } // end of visibleTicket method

    // Technicians can only take a ticket for themselves; admins can assign any technician.
    public TicketResponse assign(Long id, Long technicianId, String email) {
        Users actor = currentUser(email);
        Tickets ticket = findTicket(id);

        Users technician;
        if (technicianId == null || technicianId.equals(actor.getId())) {
            technician = actor;
        } else if (actor.getRole() == Roles.ADMIN) {
            technician = usersRepository.findById(technicianId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Technician not found"));
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only admins can assign other users");
        }

        if (technician.getRole() == Roles.USER || technician.isDisabled()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assignee must be an active technician or admin");
        }
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Closed tickets cannot be assigned");
        }

        ticket.setTechnician(technician);
        ticket.setStatus(TicketStatus.IN_PROGRESS);
        return TicketResponse.response(ticketsRepository.save(ticket));
    } // end of assign method

    // Only the assigned technician or an admin may change the status; closing records the time.
    public TicketResponse updateStatus(Long id, TicketStatus status, String email) {
        Users actor = currentUser(email);
        Tickets ticket = findTicket(id);

        boolean assignedToActor = ticket.getTechnician() != null
                && ticket.getTechnician().getId().equals(actor.getId());
        if (actor.getRole() != Roles.ADMIN && !assignedToActor) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the assigned technician or an admin can do this");
        }

        ticket.setStatus(status);
        ticket.setClosedDateTime(status == TicketStatus.CLOSED ? LocalDateTime.now() : null);
        return TicketResponse.response(ticketsRepository.save(ticket));
    } // end of updateStatus method

    // The token subject is the email; a deleted user's old token no longer works.
    private Users currentUser(String email) {
        return usersRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User no longer exists"));
    } // end of currentUser method

    private Tickets findTicket(Long id) {
        return ticketsRepository.findById(id).orElseThrow(TicketService::notFound);
    } // end of findTicket method

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found");
    } // end of notFound method
} // end of class body
