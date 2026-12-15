package org.example.backend.services;

/** Ein hochgeladenes Bild wurde nicht angenommen; reason sagt, warum. */
public class ImageRejectedException extends RuntimeException {

    public enum Reason {
        // keine JPEG-Datei oder leer
        NOT_AN_IMAGE,
        // größer als erlaubt
        TOO_LARGE,
        // dieser Nutzer hat schon zu viele Bilder gespeichert
        USER_LIMIT,
        // der gesamte Bild-Speicher ist voll (Schutz der kostenlosen Datenbank)
        STORAGE_FULL
    }

    private final Reason reason;

    public ImageRejectedException(Reason reason) {
        super("image rejected: " + reason);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
