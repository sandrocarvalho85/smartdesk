package pt.ulusofona.smartdesk.ticket.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ulusofona.smartdesk.ticket.domain.Ticket;
import pt.ulusofona.smartdesk.ticket.dto.TicketHistoryResponse;
import pt.ulusofona.smartdesk.ticket.exception.TicketAccessDeniedException;
import pt.ulusofona.smartdesk.ticket.exception.TicketNotFoundException;
import pt.ulusofona.smartdesk.ticket.repository.TicketRepository;
import pt.ulusofona.smartdesk.ticket.service.TicketActor.Role;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class TicketService {

    private final TicketRepository tickets;

    public TicketService(TicketRepository tickets) {
        this.tickets = tickets;
    }

    @Transactional
    public Ticket open(TicketActor actor, String title, String description) {
        requireRole(actor, Role.USER);
        return tickets.save(new Ticket(title, description, actor.id()));
    }

    public List<Ticket> list(TicketActor actor) {
        return switch (actor.role()) {
            case USER -> tickets.findByRequesterId(actor.id());
            case TECHNICIAN -> tickets.findAll();
        };
    }

    public Ticket findById(TicketActor actor, long id) {
        if (id <= 0) {
            throw new IllegalArgumentException("Ticket ID must be positive");
        }
        var result = switch (actor.role()) {
            case USER -> tickets.findByIdAndRequesterId(id, actor.id());
            case TECHNICIAN -> tickets.findById(id);
        };
        return result.orElseThrow(TicketNotFoundException::new);
    }

    public List<TicketHistoryResponse> history(TicketActor actor, long id) {
        return findById(actor, id).getHistory().stream().map(TicketHistoryResponse::from).toList();
    }

    @Transactional
    Ticket assignToMe(TicketActor actor, long id) {
        requireRole(actor, Role.TECHNICIAN);
        Ticket ticket = findById(actor, id);
        ticket.assignTo(actor.id());
        return ticket;
    }

    @Transactional
    public Ticket resolve(TicketActor actor, long id, String resolution) {
        requireRole(actor, Role.TECHNICIAN);
        Ticket ticket = findById(actor, id);
        if (ticket.getAssigneeId() != null && ticket.getAssigneeId() != actor.id()) {
            throw new TicketAccessDeniedException();
        }
        ticket.resolve(actor.id(), resolution);
        return ticket;
    }

    private static void requireRole(TicketActor actor, Role role) {
        if (actor.role() != role) {
            throw new TicketAccessDeniedException();
        }
    }
}
