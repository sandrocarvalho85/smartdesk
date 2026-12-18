package pt.ulusofona.smartdesk.ticket.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import pt.ulusofona.smartdesk.ticket.error.SecurityErrorHandler;

@Configuration
public class SecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, @Lazy JwtDecoder decoder,
                                            SecurityErrorHandler errors) {
        return http
                // The ticket API uses bearer headers only, never session cookies.
                .csrf(csrf -> csrf.ignoringRequestMatchers("/api/tickets", "/api/tickets/**"))
                .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.decoder(decoder))
                        .authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(handling -> handling.authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health",
                                "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/tickets", "/api/tickets/*", "/api/tickets/*/history").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/tickets", "/api/tickets/*/assign").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/tickets/*/status").authenticated()
                        .anyRequest().denyAll())
                .build();
    }
}
