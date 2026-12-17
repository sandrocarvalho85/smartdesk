package pt.ulusofona.smartdesk.ticket.service;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import pt.ulusofona.smartdesk.ticket.domain.Ticket;

@Service
public class TicketAssignmentService {
    private final TechnicianVerifier verifier;
    private final TicketService tickets;

    public TicketAssignmentService(TechnicianVerifier verifier, TicketService tickets) {
        this.verifier = verifier;
        this.tickets = tickets;
    }

    public Ticket assignToMe(Jwt authenticatedToken, long ticketId) {
        var actor = TicketActor.from(authenticatedToken);
        verifier.verify(actor, authenticatedToken.getTokenValue());
        return tickets.assignToMe(actor, ticketId);
    }
}
