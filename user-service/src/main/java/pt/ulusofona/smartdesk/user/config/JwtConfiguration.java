package pt.ulusofona.smartdesk.user.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;

@Configuration
public class JwtConfiguration {

    @Bean
    @Lazy
    JwtEncoder jwtEncoder(@Value("${smartdesk.jwt.private-key-path}") String path)
            throws IOException, GeneralSecurityException {
        try (var input = Files.newInputStream(Path.of(path))) {
            if (!(RsaKeyConverters.pkcs8().convert(input) instanceof RSAPrivateCrtKey key)
                    || key.getModulus().bitLength() < 2048) {
                throw new IllegalStateException("Expected an RSA CRT key of at least 2048 bits");
            }
            var spec = new RSAPublicKeySpec(key.getModulus(), key.getPublicExponent());
            var publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec);
            return NimbusJwtEncoder.withKeyPair(publicKey, key).build();
        }
    }
}
