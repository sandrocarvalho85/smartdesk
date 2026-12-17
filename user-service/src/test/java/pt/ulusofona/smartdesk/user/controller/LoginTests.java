package pt.ulusofona.smartdesk.user.controller;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import pt.ulusofona.smartdesk.user.domain.Role;
import pt.ulusofona.smartdesk.user.domain.UserAccount;
import pt.ulusofona.smartdesk.user.repository.UserAccountRepository;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:login;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@Transactional
class LoginTests {
    @TempDir
    static Path directory;
    private static RSAPublicKey publicKey;
    private MockMvc mvc;

    @Autowired
    private UserAccountRepository accounts;
    @Autowired
    private PasswordEncoder passwords;

    @DynamicPropertySource
    static void configureKey(DynamicPropertyRegistry registry) throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        publicKey = (RSAPublicKey) pair.getPublic();
        var key = directory.resolve("test.pem");
        Files.writeString(key, "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(pair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n");
        registry.add("smartdesk.jwt.private-key-path", key::toString);
    }

    @BeforeEach
    void setup(@Autowired WebApplicationContext context,
               @Autowired @Qualifier("springSecurityFilterChain") Filter security) {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
    }

    private UserAccount create(Role role) {
        return accounts.saveAndFlush(new UserAccount("Test Login", "test@example.test",
                passwords.encode("test-only"), role));
    }

    private org.springframework.test.web.servlet.ResultActions login(String body) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void signsDatabaseIdentityAndRole(Role role) throws Exception {
        var account = create(role);
        var response = login("""
                {"email":" TEST@example.test ","password":"test-only","role":"TECHNICIAN","id":999}
                """).andExpect(status().isOk()).andExpect(cookie().doesNotExist("JSESSIONID"))
                .andReturn().getResponse();
        var json = new ObjectMapper().readTree(response.getContentAsString());
        assertThat(json.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(json.get("expiresIn").asInt()).isEqualTo(900);
        var token = SignedJWT.parse(json.get("accessToken").asString());
        assertThat(token.getHeader().getAlgorithm().getName()).isEqualTo("RS256");
        assertThat(token.verify(new RSASSAVerifier(publicKey))).isTrue();
        var claims = token.getJWTClaimsSet();
        assertThat(claims.getSubject()).isEqualTo(account.getId().toString());
        assertThat(claims.getStringClaim("role")).isEqualTo(role.name());
        assertThat(claims.getIssuer()).isEqualTo("smartdesk-user-service");
        assertThat(claims.getAudience()).containsExactlyInAnyOrder("smartdesk-ticket-service", "smartdesk-user-service");
        var me = mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token.serialize()))
                .andExpect(status().isOk()).andReturn().getResponse();
        var identity = new ObjectMapper().readTree(me.getContentAsString());
        assertThat(identity.size()).isEqualTo(2);
        assertThat(identity.get("id").asLong()).isEqualTo(account.getId());
        assertThat(identity.get("role").asString()).isEqualTo(role.name());
        assertThat(claims.getExpirationTime().getTime() - claims.getIssueTime().getTime()).isEqualTo(900000L);
        assertThat(claims.getClaims()).doesNotContainKeys("password", "passwordHash", "email");
    }

    @Test
    void rejectsUnknownAccountAndWrongPasswordEqually() throws Exception {
        create(Role.USER);
        for (String email : new String[]{"test@example.test", "unknown@example.test"}) {
            login("""
                    {"email":"%s","password":"wrong"}
                    """.formatted(email)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.message").value("Authentication required or credentials invalid."))
                    .andExpect(jsonPath("$.path").value("/api/auth/login"));
        }
    }

    @Test
    void rejectsInactiveAccount(@Autowired JdbcTemplate jdbc, @Autowired jakarta.persistence.EntityManager em)
            throws Exception {
        var account = create(Role.USER);
        var response = login("""
                {"email":"test@example.test","password":"test-only"}
                """).andExpect(status().isOk()).andReturn().getResponse();
        String token = new ObjectMapper().readTree(response.getContentAsString()).get("accessToken").asString();
        jdbc.update("UPDATE user_accounts SET active = false WHERE id = ?", account.getId());
        em.clear();
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("Access denied."));
        login("""
                {"email":"test@example.test","password":"test-only"}
                """).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void formatsMalformedJsonAndAuthenticationErrors() throws Exception {
        login("{").andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        for (String auth : new String[]{"", "Bearer invalid"}) {
            mvc.perform(get("/api/users/me?extra=private").header("Authorization", auth))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate", "Bearer"))
                    .andExpect(jsonPath("$.length()").value(5))
                    .andExpect(jsonPath("$.timestamp").isNotEmpty())
                    .andExpect(jsonPath("$.error").value("Unauthorized"))
                    .andExpect(jsonPath("$.path").value("/api/users/me"));
        }
    }

    @Test
    void rejectsMissingOrOversizedCredentials() throws Exception {
        login("{}").andExpect(status().isUnauthorized());
        login("""
                {"email":"test@example.test","password":"%s"}
                """.formatted("x".repeat(73))).andExpect(status().isUnauthorized());
    }
}
