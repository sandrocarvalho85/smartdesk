package pt.ulusofona.smartdesk.ticket.exception;

public class TicketAccessDeniedException extends RuntimeException {
    public TicketAccessDeniedException() {
        super("Ticket operation not allowed");
    }
}
