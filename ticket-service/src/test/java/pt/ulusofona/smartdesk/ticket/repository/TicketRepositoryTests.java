package pt.ulusofona.smartdesk.ticket.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pt.ulusofona.smartdesk.ticket.domain.Ticket;
import pt.ulusofona.smartdesk.ticket.domain.TicketStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tickets;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@Transactional
class TicketRepositoryTests {

    @Autowired
    private TicketRepository tickets;

    private final Ticket open = new Ticket("Printer offline", "Cannot print reports", 1L);
    private final Ticket assigned = new Ticket("VPN unavailable", "Cannot connect remotely", 2L);
    private final Ticket resolved = new Ticket("Monitor blank", "Screen stays black", 1L);

    @BeforeEach
    void saveTickets(@Autowired EntityManager em) {
        assigned.assignTo(3L);
        resolved.assignTo(4L);
        resolved.resolve(4L, "Replaced the display cable");
        tickets.saveAllAndFlush(List.of(open, assigned, resolved));
        em.clear();
    }

    @Test
    void listsOnlyTheRequestersTicketsAcrossStatuses() {
        assertThat(tickets.findByRequesterId(1L)).extracting(Ticket::getId)
                .containsExactlyInAnyOrder(open.getId(), resolved.getId());
        assertThat(tickets.findByRequesterId(99L)).isEmpty();
    }

    @Test
    void matchesBothTicketIdAndRequester() {
        assertThat(tickets.findByIdAndRequesterId(open.getId(), 1L))
                .map(Ticket::getId).contains(open.getId());
        assertThat(tickets.findByIdAndRequesterId(open.getId(), 2L)).isEmpty();
    }

    @Test
    void excludesUnassignedTicketsAndOtherTechniciansTickets() {
        assertThat(tickets.findByAssigneeId(3L)).extracting(Ticket::getId)
                .containsExactly(assigned.getId());
    }

    @Test
    void filtersByEachStatus() {
        assertThat(tickets.findByStatus(TicketStatus.OPEN)).extracting(Ticket::getId)
                .containsExactly(open.getId());
        assertThat(tickets.findByStatus(TicketStatus.IN_PROGRESS)).extracting(Ticket::getId)
                .containsExactly(assigned.getId());
        assertThat(tickets.findByStatus(TicketStatus.RESOLVED)).extracting(Ticket::getId)
                .containsExactly(resolved.getId());
    }
}
