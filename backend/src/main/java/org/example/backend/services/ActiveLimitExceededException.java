package org.example.backend.services;

/** Ein Nutzer hat schon so viele laufende Events dieser Art, wie erlaubt sind (2 Rodas, 1 Workshop). */
public class ActiveLimitExceededException extends RuntimeException {
    public ActiveLimitExceededException(String message) {
        super(message);
    }
}
