package pt.ulusofona.smartdesk.ticket.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import pt.ulusofona.smartdesk.ticket.exception.TicketAccessDeniedException;
import pt.ulusofona.smartdesk.ticket.exception.UserServiceUnavailableException;

import java.net.http.HttpClient;
import java.time.Duration;

@Component
public class TechnicianVerifier {
    private final RestClient users;

    public TechnicianVerifier(@Value("${smartdesk.users.url}") String url,
                              @Value("${smartdesk.users.timeout}") Duration timeout) {
        var client = HttpClient.newBuilder().connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(timeout);
        users = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    void verify(TicketActor actor, String token) {
        if (actor.role() != TicketActor.Role.TECHNICIAN) {
            throw new TicketAccessDeniedException();
        }
        try {
            var response = users.get().uri("/api/users/me")
                    .headers(headers -> headers.setBearerAuth(token))
                    .retrieve().toEntity(Identity.class);
            var identity = response.getBody();
            if (response.getStatusCode().value() != 200 || identity == null) {
                throw new UserServiceUnavailableException();
            }
            if (identity.id() != actor.id() || !"TECHNICIAN".equals(identity.role())) {
                throw new TicketAccessDeniedException();
            }
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 401 || ex.getStatusCode().value() == 403) {
                throw new TicketAccessDeniedException();
            }
            throw new UserServiceUnavailableException();
        } catch (RestClientException ex) {
            throw new UserServiceUnavailableException();
        }
    }

    private record Identity(long id, String role) {
    }
}
