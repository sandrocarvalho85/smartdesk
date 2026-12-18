package pt.ulusofona.smartdesk.ticket.dto;

import pt.ulusofona.smartdesk.ticket.domain.Ticket;
import pt.ulusofona.smartdesk.ticket.domain.TicketStatus;

import java.time.Instant;

public record TicketResponse(long id, String title, String description, long requesterId,
                             Long assigneeId, TicketStatus status, String resolution,
                             Instant createdAt, Instant updatedAt, Instant resolvedAt) {

    public static TicketResponse from(Ticket ticket) {
        return new TicketResponse(ticket.getId(), ticket.getTitle(), ticket.getDescription(),
                ticket.getRequesterId(), ticket.getAssigneeId(), ticket.getStatus(),
                ticket.getResolution(), ticket.getCreatedAt(), ticket.getUpdatedAt(), ticket.getResolvedAt());
    }
}
