package pt.ulusofona.smartdesk.ticket.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class TicketStateException extends IllegalStateException {
    public TicketStateException(String message) {
        super(message);
    }
}
