package pt.ulusofona.smartdesk.user.service;

import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import pt.ulusofona.smartdesk.user.domain.UserAccount;
import pt.ulusofona.smartdesk.user.dto.LoginRequest;
import pt.ulusofona.smartdesk.user.dto.LoginResponse;
import pt.ulusofona.smartdesk.user.repository.UserAccountRepository;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class LoginService {

    private static final Duration LIFETIME = Duration.ofMinutes(15);
    private final UserAccountRepository accounts;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final String dummyHash;

    public LoginService(UserAccountRepository accounts, PasswordEncoder passwords, @Lazy JwtEncoder tokens) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.tokens = tokens;
        // Perform the same BCrypt work for unknown addresses.
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    public Optional<LoginResponse> login(LoginRequest request) {
        String password = request.password();
        if (request.email() == null || request.email().isBlank() || request.email().length() > 255
                || password == null || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return Optional.empty();
        }
        var account = accounts.findByEmail(UserAccount.normalizeEmail(request.email()));
        if (account.isEmpty()) {
            passwords.matches(password, dummyHash);
            return Optional.empty();
        }
        UserAccount user = account.get();
        if (!user.matchesPassword(password, passwords) || !user.isActive()) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer("smartdesk-user-service")
                .audience(List.of("smartdesk-ticket-service", "smartdesk-user-service"))
                .subject(user.getId().toString())
                .claim("role", user.getRole().name())
                .issuedAt(now)
                .expiresAt(now.plus(LIFETIME))
                .build();
        var header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        String token = tokens.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return Optional.of(new LoginResponse(token, "Bearer", LIFETIME.toSeconds()));
    }
}
