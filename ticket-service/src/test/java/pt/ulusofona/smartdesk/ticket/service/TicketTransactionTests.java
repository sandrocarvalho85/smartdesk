package pt.ulusofona.smartdesk.ticket.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import pt.ulusofona.smartdesk.ticket.domain.TicketStatus;
import pt.ulusofona.smartdesk.ticket.dto.TicketHistoryResponse;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:assignment_transactions;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class TicketTransactionTests {
    @Autowired private TicketService tickets;
    @Autowired private TransactionTemplate transactions;
    @Autowired private EntityManager em;
    @Autowired private JdbcTemplate jdbc;

    private final TicketActor requester = new TicketActor(1, TicketActor.Role.USER);
    private long id;

    @BeforeEach
    void openTicket() {
        id = tickets.open(requester, "Printer offline", "Cannot print reports").getId();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM ticket_history WHERE ticket_id = ?", id);
        jdbc.update("DELETE FROM tickets WHERE id = ?", id);
    }

    @Test
    void onlyOneConcurrentAssignmentCommits() throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> tryAssignment(3, barrier));
            var second = pool.submit(() -> tryAssignment(4, barrier));
            boolean firstWon = first.get(20, TimeUnit.SECONDS);
            assertThat(second.get(20, TimeUnit.SECONDS)).isNotEqualTo(firstWon);
            long winner = firstWon ? 3L : 4L;
            var stored = tickets.findById(requester, id);
            assertThat(stored.getAssigneeId()).isEqualTo(winner);
            assertThat(stored.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
            assertThat(tickets.history(requester, id)).extracting(TicketHistoryResponse::actorId)
                    .containsExactly(requester.id(), winner);
        }
    }

    private boolean tryAssignment(long technician, CyclicBarrier barrier) {
        try {
            transactions.executeWithoutResult(status -> {
                tickets.assignToMe(new TicketActor(technician, TicketActor.Role.TECHNICIAN), id);
                // Both persistence contexts must have changed the same version before either commits.
                try {
                    barrier.await(10, TimeUnit.SECONDS);
                } catch (Exception ex) {
                    throw new IllegalStateException("Assignments did not overlap", ex);
                }
            });
            return true;
        } catch (OptimisticLockingFailureException conflict) {
            return false;
        }
    }

    @Test
    void rollbackRestoresTicketAndHistoryAfterFlush() {
        assertThatThrownBy(() -> transactions.executeWithoutResult(status -> {
            tickets.assignToMe(new TicketActor(3, TicketActor.Role.TECHNICIAN), id);
            em.flush();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ticket_history WHERE ticket_id = ?",
                    Integer.class, id)).isEqualTo(2);
            throw new IllegalStateException("Simulated failure after flush");
        })).isInstanceOf(IllegalStateException.class).hasMessage("Simulated failure after flush");

        var stored = tickets.findById(requester, id);
        assertThat(stored.getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(stored.getAssigneeId()).isNull();
        assertThat(tickets.history(requester, id)).extracting(TicketHistoryResponse::newStatus)
                .containsExactly(TicketStatus.OPEN);
    }
}
