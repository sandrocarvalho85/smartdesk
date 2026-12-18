package pt.ulusofona.smartdesk.user.controller;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pt.ulusofona.smartdesk.user.dto.LoginRequest;
import pt.ulusofona.smartdesk.user.dto.LoginResponse;
import pt.ulusofona.smartdesk.user.service.LoginService;

@RestController
public class AuthController {
    private final LoginService logins;

    public AuthController(LoginService logins) {
        this.logins = logins;
    }

    @PostMapping(path = "/api/auth/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request) {
        return logins.login(request).map(ResponseEntity::ok)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
    }
}
