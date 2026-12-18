package org.example.backend.models;

import lombok.Builder;
import lombok.With;
import org.springframework.data.annotation.Id;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Ein Nutzer. Aus dem Google-/GitHub-Konto wird nur die Konto-Nummer (id) gespeichert, kein Name.
 * username: der selbst gewählte, öffentliche Name (fehlt, bis der Nutzer einen gewählt hat).
 * usernameKey: derselbe Name klein geschrieben, damit jeder Name nur einmal vergeben wird (eindeutiger Index).
 */
@Builder
@With
public record AppUser(@Id String id, String username, String usernameKey, LocalDateTime usernameChangedAt,
                      List<String> createdIds, List<String> bookmarkedIds) {
}
