package org.example.backend.services;

/** Ein Nutzer hat in kurzer Zeit zu viele Events angelegt (Schutz vor Spam). */
public class CreationLimitExceededException extends RuntimeException {
    public CreationLimitExceededException(String message) {
        super(message);
    }
}
