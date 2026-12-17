package pt.ulusofona.smartdesk.ticket.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.ulusofona.smartdesk.ticket.domain.Ticket;
import pt.ulusofona.smartdesk.ticket.domain.TicketStatus;

import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    List<Ticket> findByRequesterId(long requesterId);

    Optional<Ticket> findByIdAndRequesterId(long id, long requesterId);

    List<Ticket> findByAssigneeId(long assigneeId);

    List<Ticket> findByStatus(TicketStatus status);
}
