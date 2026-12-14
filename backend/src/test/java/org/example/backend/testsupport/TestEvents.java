package org.example.backend.testsupport;

import org.example.backend.data.LocationData;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.models.CapoEvent;
import org.example.backend.services.EventSchedule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

// Bausteine für Tests: Events relativ zu heute, damit die Tests nicht mit der Zeit veralten
public final class TestEvents {

    public static final LocationData HAMBURG = new LocationData("Germany", "Hamburg", "Hamburg", "Street", "1", "");
    public static final LocationData LISBON = new LocationData("Portugal", "Lisbon", "Lisbon", "Rua", "2", "");
    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

    private TestEvents() {
    }

    public static LocalDate inDays(int days) {
        return LocalDate.now(ZONE).plusDays(days);
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE);
    }

    // Roda um 19 Uhr an den angegebenen Tagen
    public static CapoEvent roda(String id, String creatorId, String title, LocalDate... dates) {
        List<LocalDate> sorted = Arrays.stream(dates).sorted().toList();
        LocalTime time = LocalTime.of(19, 0);
        return new CapoEvent(id, creatorId, "creator", title, "desc", "", HAMBURG, CapoEventEnumType.RODA,
                sorted, time, null, EventSchedule.expiresAt(CapoEventEnumType.RODA, sorted, time, null), now());
    }

    public static CapoEvent workshop(String id, String creatorId, String title, LocalDate start, LocalDate end) {
        List<LocalDate> dates = List.of(start);
        return new CapoEvent(id, creatorId, "creator", title, "desc", "", HAMBURG, CapoEventEnumType.WORKSHOP,
                dates, null, end, EventSchedule.expiresAt(CapoEventEnumType.WORKSHOP, dates, null, end), now());
    }

    // JSON, wie es das Formular schickt; userId/userName sind absichtlich falsch und müssen ignoriert werden
    public static String json(String type, String title, String thumbnail, String startTime, LocalDate endDate, LocalDate... dates) {
        String dateList = Arrays.stream(dates).map(date -> "\"" + date + "\"").collect(Collectors.joining(", "));
        return """
                {
                  "userId": "someone-else",
                  "userName": "fake name",
                  "eventTitle": "%s",
                  "eventDescription": "Bring water",
                  "thumbnail": "%s",
                  "locationData": {"country": "Germany", "state": "Hamburg", "city": "Hamburg", "street": "Street", "streetNumber": "1"},
                  "eventType": "%s",
                  "dates": [%s],
                  "startTime": %s,
                  "endDate": %s
                }
                """.formatted(title, thumbnail, type, dateList,
                startTime == null ? "null" : "\"" + startTime + "\"",
                endDate == null ? "null" : "\"" + endDate + "\"");
    }

    public static String rodaJson(String title, LocalDate... dates) {
        return json("RODA", title, "", "19:00", null, dates);
    }
}
