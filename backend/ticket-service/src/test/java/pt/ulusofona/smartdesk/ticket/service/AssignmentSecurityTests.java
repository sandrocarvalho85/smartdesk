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
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:assign;MODE=PostgreSQL",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "smartdesk.users.timeout=1s"
})
class AssignmentSecurityTests {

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
        return bearer(role, "3");
    }

    private String bearer(String role, String subject) throws Exception {
        var now = Instant.now();
        var claims = new JWTClaimsSet.Builder().subject(subject).claim("role", role)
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
            var result = mvc.perform(post("/api/tickets/{id}/assign", id).header("Authorization", auth))
                    .andExpect(status().is(expected));
            if (expected >= 400) {
                assertError(result, expected, "/api/tickets/" + id + "/assign");
            }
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
    void completesLifecycleWithVerifiedActorsAndOrderedHistory() throws Exception {
        String owner = bearer("USER", "51");
        String technician = bearer("TECHNICIAN");
        var response = mvc.perform(post("/api/tickets").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"Printer offline","description":"Cannot print reports",
                                 "requesterId":99,"status":"RESOLVED","role":"TECHNICIAN"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.requesterId").value(51))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.history").doesNotExist()).andReturn().getResponse();
        id = new ObjectMapper().readTree(response.getContentAsString()).get("id").asLong();
        assertThat(response.getHeader("Location")).isEqualTo("/api/tickets/" + id);
        mvc.perform(get("/api/tickets").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value((int) id));
        mvc.perform(get("/api/tickets/{id}", id).header("Authorization", technician))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Printer offline"));
        check(technician, 200, "{\"id\":3,\"role\":\"TECHNICIAN\"}", 200, false);
        String resolution = """
                {"status":"RESOLVED","resolution":"Printer reconnected"}
                """;
        resolve(bearer("TECHNICIAN", "4"), resolution, 403);
        resolve(owner, resolution, 403);
        resolve(technician, resolution, 200);
        resolve(technician, resolution, 409);
        mvc.perform(get("/api/tickets/{id}", id).header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.resolution").value("Printer reconnected"));
        mvc.perform(get("/api/tickets/{id}/history", id).header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].newStatus").value("OPEN"))
                .andExpect(jsonPath("$[1].newStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$[2].newStatus").value("RESOLVED"))
                .andExpect(jsonPath("$[2].actorId").value(3))
                .andExpect(jsonPath("$[2].ticket").doesNotExist());
    }

    private void resolve(String auth, String json, int expected) throws Exception {
        var result = mvc.perform(patch("/api/tickets/{id}/status", id).header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(expected));
        if (expected >= 400) {
            assertError(result, expected, "/api/tickets/" + id + "/status");
        }
    }

    private void assertError(org.springframework.test.web.servlet.ResultActions result, int expected, String path)
            throws Exception {
        result.andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(expected))
                .andExpect(jsonPath("$.error").value(org.springframework.http.HttpStatus.valueOf(expected).getReasonPhrase()))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.path").value(path));
    }

    @Test
    void hidesDetailsAndHistoryFromOtherUsers() throws Exception {
        String other = bearer("USER", "90");
        mvc.perform(get("/api/tickets").header("Authorization", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        for (String suffix : new String[]{"", "/history"}) {
            mvc.perform(get("/api/tickets/" + id + suffix).header("Authorization", other))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").value("Resource not found."));
        }
    }

    @Test
    void rejectsUnauthenticatedCreationAndWrongRole() throws Exception {
        String body = """
                {"title":"Printer offline","description":"Cannot print reports"}
                """;
        mvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/tickets").header("Authorization", bearer("TECHNICIAN"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void validatesRequestBodiesIdsAndTransitions() throws Exception {
        String owner = bearer("USER", "1");
        String technician = bearer("TECHNICIAN");
        mvc.perform(get("/api/tickets/0").header("Authorization", owner))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/tickets").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"title":"  abc  ","description":"Cannot print reports"}
                                """)).andExpect(status().isBadRequest());
        resolve(technician, "{\"status\":\"OPEN\",\"resolution\":\"Printer reconnected\"}", 400);
        resolve(technician, "{\"status\":\"RESOLVED\",\"resolution\":\"short\"}", 400);
        resolve(technician, "{\"status\":\"RESOLVED\",\"resolution\":\"Printer reconnected\"}", 409);
        assertThat(tickets.findById(id).orElseThrow().getStatus()).isEqualTo(TicketStatus.OPEN);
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
