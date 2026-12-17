package pt.ulusofona.smartdesk.ticket.service;

import java.util.Objects;

/** Server-side identity for service calls. Never bind this record to a request body. */
public record TicketActor(long id, Role role) {

    public enum Role { USER, TECHNICIAN }

    public TicketActor {
        if (id <= 0) {
            throw new IllegalArgumentException("User ID must be positive");
        }
        Objects.requireNonNull(role, "Role is required");
    }
}
