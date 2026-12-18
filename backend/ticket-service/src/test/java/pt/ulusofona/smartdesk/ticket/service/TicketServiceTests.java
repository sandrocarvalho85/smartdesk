package pt.ulusofona.smartdesk.ticket.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pt.ulusofona.smartdesk.ticket.domain.Ticket;
import pt.ulusofona.smartdesk.ticket.domain.TicketHistory;
import pt.ulusofona.smartdesk.ticket.domain.TicketStatus;
import pt.ulusofona.smartdesk.ticket.exception.TicketAccessDeniedException;
import pt.ulusofona.smartdesk.ticket.exception.TicketNotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pt.ulusofona.smartdesk.ticket.service.TicketActor.Role.TECHNICIAN;
import static pt.ulusofona.smartdesk.ticket.service.TicketActor.Role.USER;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tickets;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@Transactional
class TicketServiceTests {

    private final TicketActor user = new TicketActor(1, USER);
    private final TicketActor otherUser = new TicketActor(2, USER);
    private final TicketActor technician = new TicketActor(3, TECHNICIAN);
    private final TicketActor colleague = new TicketActor(4, TECHNICIAN);

    @Autowired
    private TicketService service;

    private long open(TicketActor actor) {
        return service.open(actor, "Printer offline", "Cannot print reports").getId();
    }

    @Test
    void persistsLifecycleAndActorHistory(@Autowired EntityManager em) {
        long id = open(user);
        em.flush();
        em.clear();
        service.assignToMe(technician, id);
        em.flush();
        em.clear();
        Ticket resolved = service.resolve(technician, id, "Reconnected printer");
        assertThat(resolved.getId()).isEqualTo(id);
        assertThat(resolved.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        em.flush();
        em.clear();

        Ticket stored = service.findById(user, id);
        assertThat(stored.getRequesterId()).isEqualTo(user.id());
        assertThat(stored.getAssigneeId()).isEqualTo(technician.id());
        assertThat(stored.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(stored.getResolution()).isEqualTo("Reconnected printer");
        assertThat(stored.getHistory()).extracting(TicketHistory::getActorId)
                .containsExactly(user.id(), technician.id(), technician.id());
    }

    @Test
    void restrictsListsToRequesterUnlessTechnician() {
        long first = open(user);
        long second = open(otherUser);
        assertThat(service.list(user)).extracting(Ticket::getId).containsExactly(first);
        assertThat(service.list(technician)).extracting(Ticket::getId)
                .containsExactlyInAnyOrder(first, second);
    }

    @Test
    void hidesAnotherUsersTicket() {
        long id = open(user);
        assertThatThrownBy(() -> service.findById(otherUser, id))
                .isInstanceOf(TicketNotFoundException.class);
    }

    @Test
    void reportsMissingTicketToTechnician() {
        assertThatThrownBy(() -> service.findById(technician, Long.MAX_VALUE))
                .isInstanceOf(TicketNotFoundException.class);
    }

    @Test
    void rejectsInvalidTicketId() {
        assertThatThrownBy(() -> service.findById(user, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void technicianCannotOpenTicket() {
        assertThatThrownBy(() -> open(technician)).isInstanceOf(TicketAccessDeniedException.class);
    }

    @Test
    void requesterCannotClaimTicket() {
        long id = open(user);
        assertThatThrownBy(() -> service.assignToMe(user, id))
                .isInstanceOf(TicketAccessDeniedException.class);
    }

    @Test
    void requesterCannotResolveTicket() {
        long id = open(user);
        service.assignToMe(technician, id);
        assertThatThrownBy(() -> service.resolve(user, id, "Reconnected printer"))
                .isInstanceOf(TicketAccessDeniedException.class);
    }

    @Test
    void anotherTechnicianCannotResolveTicket() {
        long id = open(user);
        Ticket assigned = service.assignToMe(technician, id);
        assertThatThrownBy(() -> service.resolve(colleague, id, "Reconnected printer"))
                .isInstanceOf(TicketAccessDeniedException.class);
        assertThat(assigned.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(assigned.getHistory()).hasSize(2);
    }

    @Test
    void cannotClaimTwice() {
        long id = open(user);
        service.assignToMe(technician, id);
        assertThatThrownBy(() -> service.assignToMe(colleague, id))
                .isInstanceOf(IllegalStateException.class);
    }
}
