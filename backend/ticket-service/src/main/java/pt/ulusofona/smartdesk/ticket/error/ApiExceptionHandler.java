package pt.ulusofona.smartdesk.ticket.error;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import pt.ulusofona.smartdesk.ticket.exception.TicketAccessDeniedException;
import pt.ulusofona.smartdesk.ticket.exception.TicketNotFoundException;
import pt.ulusofona.smartdesk.ticket.exception.TicketStateException;
import pt.ulusofona.smartdesk.ticket.exception.UserServiceUnavailableException;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    // Keep Spring MVC's HTTP status and headers, but never echo exception details.
    @Override
    protected @NonNull ResponseEntity<Object> createResponseEntity(
            @Nullable Object body, @NonNull HttpHeaders headers,
            @NonNull HttpStatusCode status, @NonNull WebRequest request) {
        String path = ((ServletWebRequest) request).getRequest().getRequestURI();
        return new ResponseEntity<>(ApiError.of(HttpStatus.valueOf(status.value()), path), headers, status);
    }

    @ExceptionHandler({TicketAccessDeniedException.class, AccessDeniedException.class})
    ResponseEntity<ApiError> forbidden(HttpServletRequest request) {
        return error(HttpStatus.FORBIDDEN, request);
    }

    @ExceptionHandler(TicketNotFoundException.class)
    ResponseEntity<ApiError> notFound(HttpServletRequest request) {
        return error(HttpStatus.NOT_FOUND, request);
    }

    @ExceptionHandler({TicketStateException.class, OptimisticLockingFailureException.class})
    ResponseEntity<ApiError> conflict(HttpServletRequest request) {
        return error(HttpStatus.CONFLICT, request);
    }

    @ExceptionHandler(UserServiceUnavailableException.class)
    ResponseEntity<ApiError> unavailable(HttpServletRequest request) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, request);
    }

    private ResponseEntity<ApiError> error(HttpStatus status, HttpServletRequest request) {
        return ResponseEntity.status(status).body(ApiError.of(status, request.getRequestURI()));
    }
}
