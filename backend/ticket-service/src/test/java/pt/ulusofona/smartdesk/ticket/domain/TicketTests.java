package pt.ulusofona.smartdesk.ticket.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketTests {

    private final Ticket ticket = new Ticket("Printer offline", "Cannot print reports", 1L);

    @Test
    void opensUnassignedWithOneHistoryEntry() {
        assertThat(ticket.getId()).isNull();
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(ticket.getRequesterId()).isEqualTo(1L);
        assertThat(ticket.getAssigneeId()).isNull();
        assertThat(ticket.getResolvedAt()).isNull();
        assertThat(ticket.getResolution()).isNull();
        assertThat(ticket.getHistory()).hasSize(1);
        TicketHistory first = ticket.getHistory().getFirst();
        assertThat(first.getPreviousStatus()).isNull();
        assertThat(first.getChangedAt()).isEqualTo(ticket.getCreatedAt());
        assertThatThrownBy(() -> ticket.getHistory().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void rejectsResolutionBeforeAssignment() {
        assertThatIllegalStateException().isThrownBy(() -> ticket.resolve(2, "Printer restarted"));
        assertThat(ticket.getHistory()).hasSize(1);
    }

    @Test
    void rejectsReassignmentAndResolutionByAnotherTechnician() {
        ticket.assignTo(2);
        assertThatIllegalStateException().isThrownBy(() -> ticket.assignTo(3));
        assertThatIllegalStateException().isThrownBy(() -> ticket.resolve(3, "Printer restarted"));
        assertThat(ticket.getAssigneeId()).isEqualTo(2L);
        assertThat(ticket.getHistory()).hasSize(2);
    }

    @Test
    void rejectsInvalidResolutionWithoutChangingState() {
        ticket.assignTo(2);
        assertThatIllegalArgumentException().isThrownBy(() -> ticket.resolve(2, "  "));
        assertThatIllegalArgumentException().isThrownBy(() -> ticket.resolve(2, "a".repeat(4001)));
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(ticket.getResolution()).isNull();
        assertThat(ticket.getResolvedAt()).isNull();
        assertThat(ticket.getHistory()).hasSize(2);
    }

    @Test
    void resolvedTicketIsFinal() {
        ticket.assignTo(2);
        ticket.resolve(2, "Printer restarted");
        assertThatIllegalStateException().isThrownBy(() -> ticket.resolve(2, "Other solution"));
        assertThatIllegalStateException().isThrownBy(() -> ticket.assignTo(3));
        assertThat(ticket.getResolution()).isEqualTo("Printer restarted");
        assertThat(ticket.getHistory()).hasSize(3);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void rejectsInvalidUserIds(long id) {
        assertThatIllegalArgumentException().isThrownBy(() -> new Ticket("Title", "Description", id));
        assertThatIllegalArgumentException().isThrownBy(() -> ticket.assignTo(id));
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.OPEN);
    }

    @Test
    void enforcesTextLimitsAfterTrimming() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Ticket(" abcd ", "Description", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Ticket("a".repeat(151), "Description", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Ticket("Title", "too short", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Ticket("Title", "a".repeat(4001), 1));
    }
}
