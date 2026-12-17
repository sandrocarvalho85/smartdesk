package pt.ulusofona.smartdesk.ticket.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Configuration
public class JwtConfiguration {
    @Bean
    @Lazy
    JwtDecoder jwtDecoder(@Value("${smartdesk.jwt.public-key-path}") String path) throws IOException {
        try (var input = Files.newInputStream(Path.of(path))) {
            var key = RsaKeyConverters.x509().convert(input);
            if (key.getModulus().bitLength() < 2048) {
                throw new IllegalStateException("Expected an RSA public key of at least 2048 bits");
            }
            return TokenValidation.decoder(key);
        }
    }
}
