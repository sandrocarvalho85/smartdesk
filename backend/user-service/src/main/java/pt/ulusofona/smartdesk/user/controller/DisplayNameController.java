package pt.ulusofona.smartdesk.user.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import pt.ulusofona.smartdesk.user.domain.UserAccount;
import pt.ulusofona.smartdesk.user.repository.UserAccountRepository;
import pt.ulusofona.smartdesk.user.service.CurrentUserService;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@RestController
public class DisplayNameController {
    private final CurrentUserService users;
    private final UserAccountRepository accounts;
    private final RestClient tickets;

    public DisplayNameController(CurrentUserService users, UserAccountRepository accounts,
                                 @Value("${TICKET_SERVICE_URL:http://127.0.0.1:8082}") String url) {
        this.users = users;
        this.accounts = accounts;
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(3));
        tickets = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    @GetMapping("/api/users/display-names")
    public Map<Long, String> displayNames(@AuthenticationPrincipal Jwt jwt) {
        long id = Long.parseLong(Objects.requireNonNull(jwt.getSubject()));
        users.requireActive(id, jwt.getClaimAsString("role"));
        var ids = new HashSet<Long>();
        ids.add(id);
        // Only Ticket Service determines which participants the caller can see.
        try {
            var visible = tickets.get().uri("/api/tickets")
                    .headers(headers -> headers.setBearerAuth(jwt.getTokenValue()))
                    .retrieve().body(Participants[].class);
            if (visible != null) {
                for (var ticket : visible) {
                    ids.add(ticket.requesterId());
                    if (ticket.assigneeId() != null) ids.add(ticket.assigneeId());
                }
            }
        } catch (RestClientException unavailable) {
            // Keep the caller's own name available when tickets cannot be retrieved.
        }
        return accounts.findAllById(ids).stream()
                .collect(Collectors.toMap(UserAccount::getId, UserAccount::getFullName));
    }

    private record Participants(long requesterId, Long assigneeId) {}
}
