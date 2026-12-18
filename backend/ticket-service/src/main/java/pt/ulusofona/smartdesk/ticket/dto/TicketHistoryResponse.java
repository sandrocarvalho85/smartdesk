package pt.ulusofona.smartdesk.ticket.dto;

import pt.ulusofona.smartdesk.ticket.domain.TicketHistory;
import pt.ulusofona.smartdesk.ticket.domain.TicketStatus;

import java.time.Instant;

public record TicketHistoryResponse(long id, long actorId, TicketStatus previousStatus,
                                    TicketStatus newStatus, Instant changedAt) {

    public static TicketHistoryResponse from(TicketHistory entry) {
        return new TicketHistoryResponse(entry.getId(), entry.getActorId(), entry.getPreviousStatus(),
                entry.getNewStatus(), entry.getChangedAt());
    }
}
