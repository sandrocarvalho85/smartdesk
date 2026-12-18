package pt.ulusofona.smartdesk.ticket.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TicketRequestTests {

    @Test
    void stripsSurroundingWhitespaceFromTitleAndDescription() {
        var request = new OpenTicketRequest("  Printer offline ", "\tCannot print reports\n");

        assertThat(request.title()).isEqualTo("Printer offline");
        assertThat(request.description()).isEqualTo("Cannot print reports");
    }

    @Test
    void stripsSurroundingWhitespaceFromResolution() {
        var request = new ResolveTicketRequest("RESOLVED", "  Restored network connection\n");

        assertThat(request.resolution()).isEqualTo("Restored network connection");
    }
}
