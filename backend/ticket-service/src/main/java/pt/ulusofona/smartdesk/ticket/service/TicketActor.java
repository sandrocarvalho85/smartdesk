package pt.ulusofona.smartdesk.ticket.service;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Objects;

/** Server-side identity for service calls. Never bind this record to a request body. */
public record TicketActor(long id, Role role) {

    public enum Role { USER, TECHNICIAN }

    public static TicketActor from(Jwt authenticatedToken) {
        String subject = Objects.requireNonNull(authenticatedToken.getSubject(), "Missing validated subject");
        return new TicketActor(Long.parseLong(subject),
                Role.valueOf(authenticatedToken.getClaimAsString("role")));
    }

    public TicketActor {
        if (id <= 0) {
            throw new IllegalArgumentException("User ID must be positive");
        }
        Objects.requireNonNull(role, "Role is required");
    }
}
