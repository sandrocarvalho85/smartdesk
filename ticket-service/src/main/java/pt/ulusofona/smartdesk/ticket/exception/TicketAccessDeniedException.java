package pt.ulusofona.smartdesk.ticket.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.FORBIDDEN)
public class TicketAccessDeniedException extends RuntimeException {
    public TicketAccessDeniedException() {
        super("Ticket operation not allowed");
    }
}
