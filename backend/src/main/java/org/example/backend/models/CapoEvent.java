package org.example.backend.models;

import lombok.With;
import org.example.backend.data.LocationData;
import org.example.backend.enums.CapoEventEnumType;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

// Ein Event ist immer genau ein Eintrag, auch als Serie: Die Termine stehen als Liste in "dates".
// Vergangene Termine werden aus der Liste gestrichen; ist der letzte vorbei, wird das Event gelöscht (siehe EventSchedule).
@With
@Document(collection = "events")
public record CapoEvent(
        @Id String id,
        // Konto-Nummer der Person, die das Event angelegt hat (wird nie öffentlich gezeigt)
        String creatorId,
        String eventTitle,
        String eventDescription,
        String thumbnail,
        LocationData locationData,
        CapoEventEnumType eventType,
        // aufsteigend sortiert; ein Einzel-Event hat genau einen Termin
        List<LocalDate> dates,
        // nur bei Rodas: Uhrzeit des Beginns (gilt für alle Termine)
        LocalTime startTime,
        // nur bei Workshops mit einem Termin, die über mehrere Tage gehen: letzter Tag
        LocalDate endDate,
        // ab diesem Zeitpunkt wird das Event gelöscht (letzter Termin vorbei + 24 Stunden)
        LocalDateTime expiresAt,
        LocalDateTime createdAt,
        // gesetzt, wenn das Event nach mehreren Meldungen ausgeblendet wurde (siehe ReportService)
        LocalDateTime hiddenAt
) {
}
