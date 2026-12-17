package pt.ulusofona.smartdesk.user.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import pt.ulusofona.smartdesk.user.domain.Role;
import pt.ulusofona.smartdesk.user.domain.UserAccount;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:users;MODE=PostgreSQL",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@Transactional
class UserAccountRepositoryTests {

    @Autowired
    private UserAccountRepository accounts;

    @Test
    void findsTheMatchingAccountByStoredEmail(@Autowired EntityManager entityManager) {
        accounts.save(new UserAccount("Ana Silva", "ana@example.test", "test-hash", Role.USER));
        UserAccount technician = accounts.saveAndFlush(
                new UserAccount("Carlos Lima", " Carlos@Example.test ", "test-hash", Role.TECHNICIAN));
        entityManager.clear();

        UserAccount found = accounts.findByEmail("carlos@example.test").orElseThrow();

        assertThat(found.getId()).isEqualTo(technician.getId());
        assertThat(found.getRole()).isEqualTo(Role.TECHNICIAN);
    }

    @Test
    void returnsEmptyWhenEmailIsUnknown() {
        assertThat(accounts.findByEmail("unknown@example.test")).isEmpty();
    }

    @Test
    void checksWhetherAnEmailIsRegistered() {
        accounts.saveAndFlush(new UserAccount("Ana Silva", "ana@example.test", "test-hash", Role.USER));

        assertThat(accounts.existsByEmail("ana@example.test")).isTrue();
        assertThat(accounts.existsByEmail("other@example.test")).isFalse();
    }
}
