package pt.ulusofona.smartdesk.user.config;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenValidationTests {
    private static KeyPair keys;
    private static JwtDecoder decoder;

    @BeforeAll
    static void setup() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = generator.generateKeyPair();
        decoder = TokenValidation.decoder((java.security.interfaces.RSAPublicKey) keys.getPublic());
    }

    private JWTClaimsSet.Builder claims() {
        var now = Instant.now();
        return new JWTClaimsSet.Builder().subject("42").claim("role", "TECHNICIAN")
                .issuer("smartdesk-user-service").audience("smartdesk-user-service")
                .issueTime(Date.from(now.minusSeconds(10))).expirationTime(Date.from(now.plusSeconds(60)));
    }

    private String sign(JWTClaimsSet.Builder claims, JWSAlgorithm algorithm, KeyPair pair) throws Exception {
        var jwt = new SignedJWT(new JWSHeader(algorithm), claims.build());
        jwt.sign(new RSASSASigner(pair.getPrivate()));
        return jwt.serialize();
    }

    @Test
    void acceptsUserServiceAudience() throws Exception {
        var token = sign(claims(), JWSAlgorithm.RS256, keys);
        assertThat(decoder.decode(token).getSubject()).isEqualTo("42");
    }

    @ParameterizedTest
    @ValueSource(strings = {"issuer", "audience", "role", "subject", "overflow", "expired",
            "missingExpiry", "future", "wrongKey", "algorithm", "missingRole", "missingSubject",
            "missingIssueTime", "excessiveLifetime", "nonCanonicalSubject"})
    void rejectsInvalidToken(String scenario) throws Exception {
        var claims = claims();
        var pair = keys;
        var algorithm = JWSAlgorithm.RS256;
        switch (scenario) {
            case "issuer" -> claims.issuer("other");
            case "audience" -> claims.audience("other");
            case "role" -> claims.claim("role", "ADMIN");
            case "subject" -> claims.subject("0");
            case "overflow" -> claims.subject("999999999999999999999");
            case "expired" -> claims.expirationTime(Date.from(Instant.now().minusSeconds(1)));
            case "missingExpiry" -> claims.expirationTime(null);
            case "future" -> claims.issueTime(Date.from(Instant.now().plusSeconds(30)));
            case "missingIssueTime" -> claims.issueTime(null);
            case "excessiveLifetime" -> claims.expirationTime(Date.from(Instant.now().plusSeconds(901)));
            case "nonCanonicalSubject" -> claims.subject("042");
            case "wrongKey" -> pair = KeyPairGenerator.getInstance("RSA").generateKeyPair();
            case "algorithm" -> algorithm = JWSAlgorithm.RS512;
            case "missingRole" -> claims.claim("role", null);
            case "missingSubject" -> claims.subject(null);
            default -> throw new IllegalArgumentException(scenario);
        }
        var token = sign(claims, algorithm, pair);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }
}
