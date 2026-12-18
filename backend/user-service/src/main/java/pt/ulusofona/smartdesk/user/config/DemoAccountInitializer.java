package pt.ulusofona.smartdesk.user.config;

import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ulusofona.smartdesk.user.domain.Role;
import pt.ulusofona.smartdesk.user.domain.UserAccount;
import pt.ulusofona.smartdesk.user.repository.UserAccountRepository;

import java.nio.charset.StandardCharsets;

@Component
@Profile("demo")
public class DemoAccountInitializer implements ApplicationRunner {

    private final UserAccountRepository accounts;
    private final PasswordEncoder encoder;
    private final Environment environment;

    public DemoAccountInitializer(UserAccountRepository accounts, PasswordEncoder encoder,
                                  Environment environment) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.environment = environment;
    }

    @Override
    @Transactional
    public void run(@NonNull ApplicationArguments args) {
        createIfMissing("Ana Silva", "ana@smartdesk.test", Role.USER, "DEMO_ANA_PASSWORD");
        createIfMissing("Bruno Santos", "bruno@smartdesk.test", Role.USER, "DEMO_BRUNO_PASSWORD");
        createIfMissing("Carlos Lima", "carlos@smartdesk.test", Role.TECHNICIAN, "DEMO_CARLOS_PASSWORD");
        createIfMissing("Diana Costa", "diana@smartdesk.test", Role.TECHNICIAN, "DEMO_DIANA_PASSWORD");
    }

    private void createIfMissing(String name, String email, Role role, String passwordKey) {
        if (accounts.existsByEmail(email)) {
            return;
        }
        String password = environment.getRequiredProperty(passwordKey);
        if (password.isBlank() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException(passwordKey + " must be nonblank and at most 72 UTF-8 bytes");
        }
        accounts.save(new UserAccount(name, email, encoder.encode(password), role));
    }
}
