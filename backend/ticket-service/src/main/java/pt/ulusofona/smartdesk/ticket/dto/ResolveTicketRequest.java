package pt.ulusofona.smartdesk.ticket.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResolveTicketRequest(
        @NotBlank @Pattern(regexp = "RESOLVED") String status,
        @NotBlank @Size(min = 10, max = 4000) String resolution) {

    public ResolveTicketRequest {
        if (resolution != null) {
            resolution = resolution.strip();
        }
    }
}
