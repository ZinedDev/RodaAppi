package org.example.backend.dto;

import java.time.LocalDateTime;

/**
 * Was die eingeloggte Person über sich selbst sieht.
 * username: selbst gewählter, öffentlicher Name; null, bis einer gewählt wurde (dann fragt das Frontend danach).
 * usernameChangeAllowedFrom: ab wann der Name wieder geändert werden darf; null = jetzt.
 */
public record MeDto(String id, String username, LocalDateTime usernameChangeAllowedFrom) {
}
