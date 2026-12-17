package it_service_desk_api.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// A message on a ticket, written by its requester, a technician or an admin. Comments are never edited.
@Getter
@NoArgsConstructor
@Entity
@Table (name = "ticket_comments")
public class TicketComments {
    @Id
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "ticket_id", nullable = false)
    private Tickets ticket;

    @ManyToOne
    @JoinColumn(name = "author_id", nullable = false)
    private Users author;

    @Column (nullable = false, length = 2000)
    private String text;

    @Column (nullable = false)
    private LocalDateTime createdDateTime;

    public TicketComments(Tickets ticket, Users author, String text, LocalDateTime createdDateTime) {
        this.ticket = ticket;
        this.author = author;
        this.text = text;
        this.createdDateTime = createdDateTime;
    } // end of constructor
} // end of class body
