package pt.ulusofona.smartdesk.ticket.exception;

public class UserServiceUnavailableException extends RuntimeException {
    public UserServiceUnavailableException() {
        super("Cannot verify technician");
    }
}
