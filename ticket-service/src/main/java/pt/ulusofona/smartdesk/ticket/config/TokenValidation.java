package pt.ulusofona.smartdesk.ticket.config;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.Set;

final class TokenValidation {
    private TokenValidation() {
    }

    static NimbusJwtDecoder decoder(RSAPublicKey key) {
        var decoder = NimbusJwtDecoder.withPublicKey(key).signatureAlgorithm(SignatureAlgorithm.RS256).build();
        var timestamps = new JwtTimestampValidator(Duration.ZERO);
        decoder.setJwtValidator(jwt -> {
            if (!validClaims(jwt)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
            }
            return timestamps.validate(jwt);
        });
        return decoder;
    }

    private static boolean validClaims(Jwt jwt) {
        if (!"smartdesk-user-service".equals(jwt.getClaimAsString("iss"))
                || jwt.getAudience() == null || !jwt.getAudience().contains("smartdesk-ticket-service")
                || jwt.getExpiresAt() == null || jwt.getIssuedAt() == null
                || jwt.getIssuedAt().isAfter(java.time.Instant.now())
                || jwt.getExpiresAt().isAfter(jwt.getIssuedAt().plusSeconds(900))
                || !(jwt.getClaims().get("role") instanceof String role)
                || !Set.of("USER", "TECHNICIAN").contains(role)) {
            return false;
        }
        String subject = jwt.getSubject();
        if (subject == null) {
            return false;
        }
        try {
            long id = Long.parseLong(subject);
            return id > 0 && Long.toString(id).equals(subject);
        } catch (NumberFormatException ex) {
            return false;
        }
    }
}
