package pt.ulusofona.smartdesk.user.service;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ulusofona.smartdesk.user.dto.CurrentUser;
import pt.ulusofona.smartdesk.user.repository.UserAccountRepository;

@Service
public class CurrentUserService {
    private final UserAccountRepository accounts;

    public CurrentUserService(UserAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    public CurrentUser requireActive(long id, String role) {
        return accounts.findById(id)
                .filter(account -> account.isActive() && account.getRole().name().equals(role))
                .map(account -> new CurrentUser(account.getId(), account.getRole()))
                .orElseThrow(() -> new AccessDeniedException("Account unavailable"));
    }
}
