package pt.ulusofona.smartdesk.user.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ulusofona.smartdesk.user.domain.UserAccount;
import pt.ulusofona.smartdesk.user.exception.UserAccountNotFoundException;
import pt.ulusofona.smartdesk.user.repository.UserAccountRepository;

@Service
@Transactional(readOnly = true)
public class UserAccountService {

    private final UserAccountRepository accounts;

    public UserAccountService(UserAccountRepository accounts) {
        this.accounts = accounts;
    }

    public UserAccount findById(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Account ID must be positive");
        }
        return accounts.findById(id).orElseThrow(UserAccountNotFoundException::new);
    }

    public UserAccount findByEmail(String email) {
        return accounts.findByEmail(UserAccount.normalizeEmail(email))
                .orElseThrow(UserAccountNotFoundException::new);
    }

    public boolean existsByEmail(String email) {
        return accounts.existsByEmail(UserAccount.normalizeEmail(email));
    }
}
