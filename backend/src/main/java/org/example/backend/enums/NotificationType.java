package org.example.backend.enums;

public enum NotificationType {
    EVENT_CHANGED,
    EVENT_DELETED,
    // an die Person, die das Event angelegt hat: nach mehreren Meldungen ausgeblendet
    EVENT_HIDDEN
}
