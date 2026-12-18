package org.example.backend.dto;

import org.example.backend.data.LocationData;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.models.CapoEvent;
import org.example.backend.services.EventSchedule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

// Was das Frontend von einem Event sieht. Öffentlich abrufbar, darum keine Daten über die Person,
// die das Event angelegt hat (keine Login-ID, kein Name aus dem Google-/GitHub-Konto).
public record CapoEventDto(
        String id,
        // true nur für die Person, die das Event angelegt hat und gerade eingeloggt ist
        boolean ownedByMe,
        String eventTitle,
        String eventDescription,
        String thumbnail,
        LocationData locationData,
        CapoEventEnumType eventType,
        List<LocalDate> dates,
        LocalTime startTime,
        LocalDate endDate,
        // der nächste Termin, der noch nicht vorbei ist (sonst der letzte)
        LocalDate nextDate,
        // true: alle Termine sind vorbei; das Event wird nur noch ausgegraut gezeigt und bald gelöscht
        boolean over,
        LocalDateTime createdAt) {

    // viewerId: ID der eingeloggten Person aus dem Login, oder null für Besucher ohne Login
    public static CapoEventDto from(CapoEvent event, LocalDateTime now, String viewerId) {
        boolean ownedByMe = viewerId != null && viewerId.equals(event.creatorId());
        return new CapoEventDto(
                event.id(), ownedByMe, event.eventTitle(), event.eventDescription(),
                event.thumbnail(), event.locationData(), event.eventType(),
                EventSchedule.remainingDates(event, now), event.startTime(), event.endDate(),
                EventSchedule.nextDate(event, now), EventSchedule.isOver(event, now), event.createdAt());
    }
}
