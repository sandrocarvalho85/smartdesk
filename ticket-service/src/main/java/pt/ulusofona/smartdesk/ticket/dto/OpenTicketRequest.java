package pt.ulusofona.smartdesk.ticket.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OpenTicketRequest(
        @NotBlank @Size(min = 5, max = 150) String title,
        @NotBlank @Size(min = 10, max = 4000) String description) {

    public OpenTicketRequest {
        if (title != null) {
            title = title.strip();
        }
        if (description != null) {
            description = description.strip();
        }
    }
}
