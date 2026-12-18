package pt.ulusofona.smartdesk.user.dto;

import org.jspecify.annotations.NonNull;

public record LoginRequest(String email, String password) {
    @Override
    public @NonNull String toString() {
        return "LoginRequest[redacted]";
    }
}
