package pt.ulusofona.smartdesk.user.exception;

public class UserAccountNotFoundException extends RuntimeException {

    public UserAccountNotFoundException() {
        super("User account not found");
    }
}
