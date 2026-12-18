package pt.ulusofona.smartdesk.ticket.domain;

import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tickets;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@Transactional
class TicketPersistenceTests {

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    private Ticket openTicket() {
        Ticket ticket = new Ticket("Printer offline", "Cannot print reports", 1L);
        em.persist(ticket);
        em.flush();
        em.clear();
        return em.find(Ticket.class, ticket.getId());
    }

    @Test
    void savesTransitionsAndReloadsOrderedHistory() {
        Ticket ticket = openTicket();
        Long initialVersion = ticket.getVersion();
        ticket.assignTo(2);
        em.flush();
        em.clear();
        Ticket assigned = em.find(Ticket.class, ticket.getId());
        assertThat(assigned.getVersion()).isGreaterThan(initialVersion);
        assigned.resolve(2, "Printer restarted");
        em.flush();
        em.clear();

        Ticket stored = em.find(Ticket.class, ticket.getId());
        assertThat(stored.getTitle()).isEqualTo("Printer offline");
        assertThat(stored.getDescription()).isEqualTo("Cannot print reports");
        assertThat(stored.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(stored.getUpdatedAt()).isEqualTo(stored.getResolvedAt());
        assertThat(stored.getHistory()).extracting(TicketHistory::getActorId).containsExactly(1L, 2L, 2L);
        assertThat(stored.getHistory()).extracting(TicketHistory::getNewStatus)
                .containsExactly(TicketStatus.OPEN, TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED);
        assertThat(stored.getHistory()).extracting(TicketHistory::getPreviousStatus)
                .containsExactly(null, TicketStatus.OPEN, TicketStatus.IN_PROGRESS);
        assertThat(stored.getHistory()).allSatisfy(entry -> {
            assertThat(entry.getId()).isNotNull();
            assertThat(entry.getTicket()).isSameAs(stored);
        });
    }

    @Test
    void detectsStaleVersionOnAssignment() {
        Ticket ticket = openTicket();
        // Simulate a competing update while the managed entity retains its old version.
        jdbc.update("UPDATE tickets SET version = version + 1 WHERE id = ?", ticket.getId());
        ticket.assignTo(2);
        assertThatThrownBy(em::flush).isInstanceOf(OptimisticLockException.class);
    }

    @Test
    void databaseRejectsOrphanHistory() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO ticket_history (ticket_id, actor_id, new_status, changed_at)
                VALUES (-1, 1, 'OPEN', CURRENT_TIMESTAMP)
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsResolvedTicketWithoutResolution() {
        Ticket ticket = openTicket();
        assertThatThrownBy(() -> jdbc.update("""
                UPDATE tickets SET status = 'RESOLVED', assignee_id = 2, resolved_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, ticket.getId())).isInstanceOf(DataIntegrityViolationException.class);
    }
}
