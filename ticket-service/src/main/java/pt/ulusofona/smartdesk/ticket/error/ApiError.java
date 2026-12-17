package pt.ulusofona.smartdesk.ticket.error;

import org.springframework.http.HttpStatus;

import java.time.Instant;

public record ApiError(Instant timestamp, int status, String error, String message, String path) {

    static ApiError of(HttpStatus status, String path) {
        String message = switch (status) {
            case BAD_REQUEST -> "Invalid request. Check the JSON, fields and parameters.";
            case UNAUTHORIZED -> "Authentication required or credentials invalid.";
            case FORBIDDEN -> "Access denied.";
            case NOT_FOUND -> "Resource not found.";
            case CONFLICT -> "Ticket state conflict. Reload the ticket and check its status.";
            case SERVICE_UNAVAILABLE -> "Technician verification unavailable. Try again later.";
            default -> status.getReasonPhrase();
        };
        return new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message, path);
    }
}
