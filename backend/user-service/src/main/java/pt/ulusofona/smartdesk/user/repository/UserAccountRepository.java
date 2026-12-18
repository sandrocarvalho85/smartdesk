package pt.ulusofona.smartdesk.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.ulusofona.smartdesk.user.domain.UserAccount;

import java.util.Optional;

/** Email lookups expect the same trimmed, lowercase format stored by UserAccount. */
public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByEmail(String email);

    boolean existsByEmail(String email);
}
