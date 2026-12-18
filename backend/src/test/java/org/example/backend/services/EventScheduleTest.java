package org.example.backend.services;

import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.models.CapoEvent;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventScheduleTest {

    private static final LocalDate MONDAY = LocalDate.of(2027, 3, 1);
    private static final LocalTime SEVEN_PM = LocalTime.of(19, 0);

    private static CapoEvent roda(LocalDate... dates) {
        List<LocalDate> list = List.of(dates);
        return new CapoEvent("r", "u", "Roda", "", "", null, CapoEventEnumType.RODA, list, SEVEN_PM, null,
                EventSchedule.expiresAt(CapoEventEnumType.RODA, list, SEVEN_PM, null), null, null);
    }

    private static CapoEvent workshop(LocalDate start, LocalDate end) {
        List<LocalDate> list = List.of(start);
        return new CapoEvent("w", "u", "Workshop", "", "", null, CapoEventEnumType.WORKSHOP, list, null, end,
                EventSchedule.expiresAt(CapoEventEnumType.WORKSHOP, list, null, end), null, null);
    }

    @Test
    void roda_isOverSixHoursAfterStart_andRemoved24HoursLater() {
        assertEquals(LocalDateTime.of(2027, 3, 2, 1, 0), EventSchedule.overAt(CapoEventEnumType.RODA, MONDAY, SEVEN_PM, null));
        assertEquals(LocalDateTime.of(2027, 3, 3, 1, 0), EventSchedule.removeAt(CapoEventEnumType.RODA, MONDAY, SEVEN_PM, null));
    }

    @Test
    void workshop_isOverAtEndOfItsLastDay() {
        assertEquals(LocalDateTime.of(2027, 3, 2, 0, 0), EventSchedule.overAt(CapoEventEnumType.WORKSHOP, MONDAY, null, null));
        assertEquals(LocalDateTime.of(2027, 3, 4, 0, 0), EventSchedule.overAt(CapoEventEnumType.WORKSHOP, MONDAY, null, MONDAY.plusDays(2)));
        assertEquals(LocalDateTime.of(2027, 3, 5, 0, 0), workshop(MONDAY, MONDAY.plusDays(2)).expiresAt());
    }

    @Test
    void singleEvent_isGreyedOutBetweenOverAndRemoval() {
        CapoEvent event = roda(MONDAY);

        LocalDateTime during = LocalDateTime.of(2027, 3, 1, 22, 0);
        assertFalse(EventSchedule.isOver(event, during));

        LocalDateTime dayAfter = LocalDateTime.of(2027, 3, 2, 10, 0);
        assertTrue(EventSchedule.isOver(event, dayAfter));
        assertEquals(List.of(MONDAY), EventSchedule.remainingDates(event, dayAfter));
        assertTrue(event.expiresAt().isAfter(dayAfter));

        LocalDateTime twoDaysAfter = LocalDateTime.of(2027, 3, 3, 10, 0);
        assertTrue(EventSchedule.remainingDates(event, twoDaysAfter).isEmpty());
        assertFalse(event.expiresAt().isAfter(twoDaysAfter));
    }

    @Test
    void series_dropsPastDates_butStaysUntilLastDateIsOver() {
        CapoEvent series = roda(MONDAY, MONDAY.plusDays(7), MONDAY.plusDays(14));

        LocalDateTime afterFirst = LocalDateTime.of(2027, 3, 4, 12, 0);
        assertEquals(List.of(MONDAY.plusDays(7), MONDAY.plusDays(14)), EventSchedule.remainingDates(series, afterFirst));
        assertEquals(MONDAY.plusDays(7), EventSchedule.nextDate(series, afterFirst));
        assertFalse(EventSchedule.isOver(series, afterFirst));

        // erster Termin vorbei, aber noch keine 24 Stunden her: Termin steht noch in der Liste, der nächste zählt
        LocalDateTime rightAfterFirst = LocalDateTime.of(2027, 3, 2, 8, 0);
        assertEquals(3, EventSchedule.remainingDates(series, rightAfterFirst).size());
        assertEquals(MONDAY.plusDays(7), EventSchedule.nextDate(series, rightAfterFirst));

        LocalDateTime afterLast = LocalDateTime.of(2027, 3, 16, 8, 0);
        assertTrue(EventSchedule.isOver(series, afterLast));
        assertEquals(MONDAY.plusDays(14), EventSchedule.nextDate(series, afterLast));
    }
}
