package pt.ulusofona.smartdesk.user.domain;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:users;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@Transactional
class UserAccountTests {

    @ParameterizedTest
    @EnumSource(Role.class)
    void persistsAndReloadsAccount(Role role, @Autowired EntityManager em) {
        UserAccount account = new UserAccount(" Ana Silva ", " Ana@Example.test ", "test-hash", role);
        em.persist(account);
        em.flush();
        em.clear();

        UserAccount stored = em.find(UserAccount.class, account.getId());
        assertThat(stored.getFullName()).isEqualTo("Ana Silva");
        assertThat(stored.getEmail()).isEqualTo("ana@example.test");
        assertThat(stored.passwordHash()).isEqualTo("test-hash");
        assertThat(stored.getRole()).isEqualTo(role);
        assertThat(stored.isActive()).isTrue();
        assertThat(stored.getCreatedAt()).isNotNull();
    }

    @Test
    void rejectsDuplicateEmail(@Autowired JdbcTemplate jdbc) {
        String insert = "INSERT INTO user_accounts (full_name, email, password_hash, role) "
                + "VALUES ('Ana', 'ana@example.test', 'test-hash', 'USER')";
        jdbc.update(insert);
        assertThatThrownBy(() -> jdbc.update(insert))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    }

    @Test
    void rejectsUnknownRole(@Autowired JdbcTemplate jdbc) {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO user_accounts (full_name, email, password_hash, role)
                VALUES ('Ana', 'ana@example.test', 'test-hash', 'UNKNOWN')
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsMissingHash() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                new UserAccount("Ana", "ana@example.test", " ", Role.USER));
    }
}
