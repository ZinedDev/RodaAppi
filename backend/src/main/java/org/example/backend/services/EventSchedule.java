package org.example.backend.services;

import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.models.CapoEvent;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Die Zeit-Regeln für Events an einer Stelle:
 * - Eine Roda gilt 6 Stunden nach ihrem Beginn als vorbei.
 * - Ein Workshop gilt als vorbei, wenn sein (letzter) Tag zu Ende ist.
 * - 24 Stunden danach wird der Termin gestrichen. War es der letzte, wird das ganze Event gelöscht.
 * In den 24 Stunden dazwischen ist das Event noch zu finden, aber ausgegraut.
 */
public final class EventSchedule {

    public static final int RODA_HOURS_UNTIL_OVER = 6;
    public static final int HOURS_UNTIL_REMOVAL = 24;

    private EventSchedule() {
    }

    public static LocalDateTime overAt(CapoEventEnumType type, LocalDate date, LocalTime startTime, LocalDate endDate) {
        if (type == CapoEventEnumType.RODA && startTime != null) {
            return date.atTime(startTime).plusHours(RODA_HOURS_UNTIL_OVER);
        }
        LocalDate lastDay = endDate != null && endDate.isAfter(date) ? endDate : date;
        return lastDay.plusDays(1).atStartOfDay();
    }

    public static LocalDateTime removeAt(CapoEventEnumType type, LocalDate date, LocalTime startTime, LocalDate endDate) {
        return overAt(type, date, startTime, endDate).plusHours(HOURS_UNTIL_REMOVAL);
    }

    // Zeitpunkt, ab dem das ganze Event gelöscht wird; dates muss sortiert und nicht leer sein
    public static LocalDateTime expiresAt(CapoEventEnumType type, List<LocalDate> dates, LocalTime startTime, LocalDate endDate) {
        return removeAt(type, dates.getLast(), startTime, endDate);
    }

    // letzter Tag eines Termins (nur Workshops mit Enddatum gehen über mehrere Tage)
    public static LocalDate lastDayOf(CapoEvent event, LocalDate date) {
        return event.endDate() != null && event.endDate().isAfter(date) ? event.endDate() : date;
    }

    public static boolean isDateOver(CapoEvent event, LocalDate date, LocalDateTime now) {
        return !overAt(event.eventType(), date, event.startTime(), event.endDate()).isAfter(now);
    }

    // die Termine, die noch nicht gestrichen sind
    public static List<LocalDate> remainingDates(CapoEvent event, LocalDateTime now) {
        return event.dates().stream()
                .filter(date -> removeAt(event.eventType(), date, event.startTime(), event.endDate()).isAfter(now))
                .toList();
    }

    public static LocalDate nextDate(CapoEvent event, LocalDateTime now) {
        return event.dates().stream()
                .filter(date -> !isDateOver(event, date, now))
                .findFirst()
                .orElse(event.dates().getLast());
    }

    public static boolean isOver(CapoEvent event, LocalDateTime now) {
        return isDateOver(event, event.dates().getLast(), now);
    }
}
