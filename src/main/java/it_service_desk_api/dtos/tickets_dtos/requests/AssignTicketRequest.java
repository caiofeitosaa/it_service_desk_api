package it_service_desk_api.dtos.tickets_dtos.requests;

// A null technicianId means "assign to me"; only admins may assign someone else.
public record AssignTicketRequest (Long technicianId) {}
