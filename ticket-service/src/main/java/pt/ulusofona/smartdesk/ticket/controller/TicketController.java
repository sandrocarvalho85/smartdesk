package pt.ulusofona.smartdesk.ticket.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import pt.ulusofona.smartdesk.ticket.dto.OpenTicketRequest;
import pt.ulusofona.smartdesk.ticket.dto.ResolveTicketRequest;
import pt.ulusofona.smartdesk.ticket.dto.TicketHistoryResponse;
import pt.ulusofona.smartdesk.ticket.dto.TicketResponse;
import pt.ulusofona.smartdesk.ticket.service.TicketActor;
import pt.ulusofona.smartdesk.ticket.service.TicketAssignmentService;
import pt.ulusofona.smartdesk.ticket.service.TicketService;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {
    private final TicketService tickets;
    private final TicketAssignmentService assignments;

    public TicketController(TicketService tickets, TicketAssignmentService assignments) {
        this.tickets = tickets;
        this.assignments = assignments;
    }

    @PostMapping
    public ResponseEntity<TicketResponse> open(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody OpenTicketRequest request) {
        var ticket = tickets.open(TicketActor.from(jwt), request.title(), request.description());
        return ResponseEntity.created(URI.create("/api/tickets/" + ticket.getId()))
                .body(TicketResponse.from(ticket));
    }

    @GetMapping
    public List<TicketResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return tickets.list(TicketActor.from(jwt)).stream().map(TicketResponse::from).toList();
    }

    @GetMapping("/{id}")
    public TicketResponse details(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return TicketResponse.from(tickets.findById(TicketActor.from(jwt), id));
    }

    @GetMapping("/{id}/history")
    public List<TicketHistoryResponse> history(@AuthenticationPrincipal Jwt jwt,
                                                @PathVariable @Positive long id) {
        return tickets.history(TicketActor.from(jwt), id);
    }

    @PostMapping("/{id}/assign")
    public TicketResponse assign(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id) {
        return TicketResponse.from(assignments.assignToMe(jwt, id));
    }

    @PatchMapping("/{id}/status")
    public TicketResponse resolve(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive long id,
                                  @Valid @RequestBody ResolveTicketRequest request) {
        return TicketResponse.from(tickets.resolve(TicketActor.from(jwt), id, request.resolution()));
    }
}
