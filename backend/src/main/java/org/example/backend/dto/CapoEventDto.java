package org.example.backend.dto;

import org.example.backend.data.LocationData;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.models.CapoEvent;
import org.example.backend.services.EventSchedule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

// Was das Frontend von einem Event sieht
public record CapoEventDto(
        String id,
        String creatorId,
        String creatorName,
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

    public static CapoEventDto from(CapoEvent event, LocalDateTime now) {
        return new CapoEventDto(
                event.id(), event.creatorId(), event.creatorName(), event.eventTitle(), event.eventDescription(),
                event.thumbnail(), event.locationData(), event.eventType(),
                EventSchedule.remainingDates(event, now), event.startTime(), event.endDate(),
                EventSchedule.nextDate(event, now), EventSchedule.isOver(event, now), event.createdAt());
    }
}
