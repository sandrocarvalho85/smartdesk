package pt.ulusofona.smartdesk.user.dto;

import pt.ulusofona.smartdesk.user.domain.Role;

public record CurrentUser(long id, Role role) {
}
