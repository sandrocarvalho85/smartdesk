package pt.ulusofona.smartdesk.user.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ulusofona.smartdesk.user.dto.CurrentUser;
import pt.ulusofona.smartdesk.user.service.CurrentUserService;

import java.util.Objects;

@RestController
public class CurrentUserController {
    private final CurrentUserService users;

    public CurrentUserController(CurrentUserService users) {
        this.users = users;
    }

    @GetMapping("/api/users/me")
    public CurrentUser currentUser(@AuthenticationPrincipal Jwt jwt) {
        String subject = Objects.requireNonNull(jwt.getSubject(), "Missing validated subject");
        return users.requireActive(Long.parseLong(subject), jwt.getClaimAsString("role"));
    }
}
