package pt.ulusofona.smartdesk.user.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("demo")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
class DemoAccountInitializerTests {

    private static final Map<String, String> ROLES = Map.of(
            "ana", "USER", "bruno", "USER", "carlos", "TECHNICIAN", "diana", "TECHNICIAN");

    @DynamicPropertySource
    static void demoPasswords(DynamicPropertyRegistry registry) {
        for (String name : ROLES.keySet()) {
            String password = UUID.randomUUID().toString();
            registry.add("DEMO_" + name.toUpperCase(java.util.Locale.ROOT) + "_PASSWORD", () -> password);
        }
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void createsActiveAccountsWithMatchingHashes(@Autowired PasswordEncoder encoder,
                                                 @Autowired org.springframework.core.env.Environment env) {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_accounts", Integer.class)).isEqualTo(4);
        ROLES.forEach((name, role) -> {
            String hash = jdbc.queryForObject(
                    "SELECT password_hash FROM user_accounts WHERE email = ? AND role = ? AND active",
                    String.class, name + "@smartdesk.test", role);
            assertThat(hash).startsWith("{bcrypt}");
            String key = "DEMO_" + name.toUpperCase(java.util.Locale.ROOT) + "_PASSWORD";
            assertThat(encoder.matches(env.getRequiredProperty(key), hash)).isTrue();
        });
    }

    @Test
    void secondRunPreservesAllAccounts(@Autowired DemoAccountInitializer initializer,
                                       @Autowired ApplicationArguments args) {
        String query = "SELECT * FROM user_accounts ORDER BY id";
        var before = jdbc.queryForList(query);
        initializer.run(args);
        assertThat(jdbc.queryForList(query)).isEqualTo(before);
    }
}
