package pt.ulusofona.smartdesk.ticket.service;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.WebApplicationContext;
import pt.ulusofona.smartdesk.ticket.domain.Ticket;
import pt.ulusofona.smartdesk.ticket.domain.TicketStatus;
import pt.ulusofona.smartdesk.ticket.repository.TicketRepository;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:assign;MODE=PostgreSQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "smartdesk.users.timeout=1s"
})
@Import(AssignmentSecurityTests.TestEndpoint.class)
class AssignmentSecurityTests {
    @TestComponent
    @RestController
    static class TestEndpoint {
        @Autowired
        private TicketAssignmentService service;

        @PostMapping("/api/tickets/{id}/assign")
        String claim(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
            return service.assignToMe(jwt, id).getStatus().name();
        }
    }

    @TempDir
    static Path directory;
    private static KeyPair keys;
    private static HttpServer server;
    private final AtomicInteger calls = new AtomicInteger();
    private MockMvc mvc;
    private long id;
    @Autowired
    private TicketRepository tickets;

    @DynamicPropertySource
    static void setup(DynamicPropertyRegistry registry) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        registry.add("smartdesk.users.url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = generator.generateKeyPair();
        var path = directory.resolve("public.pem");
        Files.writeString(path, "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(keys.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----\n");
        registry.add("smartdesk.jwt.public-key-path", path::toString);
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    @BeforeEach
    void prepare(@Autowired WebApplicationContext context,
                 @Autowired @Qualifier("springSecurityFilterChain") Filter security) {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        id = tickets.saveAndFlush(new Ticket("Test ticket", "Cannot print reports", 1)).getId();
    }

    private String bearer(String role) throws Exception {
        var now = Instant.now();
        var claims = new JWTClaimsSet.Builder().subject("3").claim("role", role)
                .issuer("smartdesk-user-service").audience("smartdesk-ticket-service")
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(900))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner(keys.getPrivate()));
        return "Bearer " + jwt.serialize();
    }

    private void check(String auth, int upstream, String json, int expected, boolean slow) throws Exception {
        server.createContext("/api/users/me", exchange -> {
            try (exchange) {
                calls.incrementAndGet();
                if (slow) {
                    try {
                        Thread.sleep(1500);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                }
                var bytes = json.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                boolean forwarded = auth.equals(exchange.getRequestHeaders().getFirst("Authorization"));
                exchange.sendResponseHeaders(forwarded ? upstream : 400, bytes.length);
                exchange.getResponseBody().write(bytes);
            }
        });
        try {
            mvc.perform(post("/api/tickets/{id}/assign", id).header("Authorization", auth))
                    .andExpect(status().is(expected));
            var stored = tickets.findById(id).orElseThrow();
            if (expected == 200) {
                assertThat(stored.getAssigneeId()).isEqualTo(3L);
            } else {
                assertThat(stored.getStatus()).isEqualTo(TicketStatus.OPEN);
            }
        } finally {
            server.removeContext("/api/users/me");
        }
    }

    @Test
    void verifiesBeforeAssigning() throws Exception {
        check(bearer("TECHNICIAN"), 200, "{\"id\":3,\"role\":\"TECHNICIAN\"}", 200, false);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void rejectsInvalidTokenAndUserLocally() throws Exception {
        check("Bearer invalid", 200, "{}", 401, false);
        check(bearer("USER"), 200, "{}", 403, false);
        assertThat(calls.get()).isZero();
    }

    @Test
    void rejectsDifferentOrInactiveTechnician() throws Exception {
        check(bearer("TECHNICIAN"), 200, "{\"id\":4,\"role\":\"TECHNICIAN\"}", 403, false);
        check(bearer("TECHNICIAN"), 200, "{\"id\":3,\"role\":\"USER\"}", 403, false);
        check(bearer("TECHNICIAN"), 403, "{}", 403, false);
    }

    @Test
    void handlesOutageAndTimeout() throws Exception {
        check(bearer("TECHNICIAN"), 503, "{}", 503, false);
        check(bearer("TECHNICIAN"), 200, "{\"id\":3,\"role\":\"TECHNICIAN\"}", 503, true);
    }
}
