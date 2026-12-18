package pt.ulusofona.smartdesk.user.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LoginRequestTests {

    @Test
    void keepsCredentialsOutOfLogMessages() {
        var request = new LoginRequest("person@example.test", "sensitive-value");

        assertThat(request.toString()).doesNotContain(request.email(), request.password());
    }
}
