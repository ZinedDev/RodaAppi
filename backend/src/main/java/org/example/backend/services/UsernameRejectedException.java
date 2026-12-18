package org.example.backend.services;

/** Der gewünschte Nutzername wurde abgelehnt; reason sagt dem Frontend, warum. */
public class UsernameRejectedException extends RuntimeException {

    public enum Reason { TOO_SHORT, TOO_LONG, INVALID_CHARACTERS, NOT_ALLOWED, TAKEN, TOO_SOON }

    private final Reason reason;

    public UsernameRejectedException(Reason reason) {
        super("username rejected: " + reason);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
