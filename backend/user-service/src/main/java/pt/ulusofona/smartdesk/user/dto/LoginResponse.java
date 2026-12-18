package pt.ulusofona.smartdesk.user.dto;

import org.jspecify.annotations.NonNull;

public record LoginResponse(String accessToken, String tokenType, long expiresIn) {
    @Override
    public @NonNull String toString() {
        return "LoginResponse[redacted]";
    }
}
