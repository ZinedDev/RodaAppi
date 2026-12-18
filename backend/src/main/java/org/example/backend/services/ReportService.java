package org.example.backend.services;

import org.example.backend.enums.NotificationType;
import org.example.backend.enums.ReportReason;
import org.example.backend.models.CapoEvent;
import org.example.backend.models.EventReport;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.repositories.EventReportRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.NoSuchElementException;

/**
 * Melden-Knopf: Eingeloggte Nutzer können ein fremdes Event melden (z. B. anstößiges Bild, Spam).
 * - Jede Person kann ein Event nur einmal melden.
 * - Haben genug verschiedene Personen ein Event gemeldet (app.reports.hide-after, Standard 3),
 *   wird es automatisch ausgeblendet. Nur die Person, die es angelegt hat, sieht es dann noch
 *   (mit Hinweis) und bekommt eine Benachrichtigung.
 * - Ändert sie das Event, wird es erneut geprüft (Wortliste) und wieder sichtbar; die alten Meldungen verfallen.
 * - Gegen Missbrauch: höchstens app.reports.max-per-day Meldungen pro Person und Tag (Standard 20).
 */
@Service
public class ReportService {

    private final EventReportRepository reportRepo;
    private final CapoEventRepository eventRepo;
    private final NotificationService notificationService;
    private final Clock clock;
    private final int hideAfter;
    private final int maxPerDay;

    public ReportService(EventReportRepository reportRepo, CapoEventRepository eventRepo,
                         NotificationService notificationService, Clock clock,
                         @Value("${app.reports.hide-after:3}") int hideAfter,
                         @Value("${app.reports.max-per-day:20}") int maxPerDay) {
        this.reportRepo = reportRepo;
        this.eventRepo = eventRepo;
        this.notificationService = notificationService;
        this.clock = clock;
        this.hideAfter = hideAfter;
        this.maxPerDay = maxPerDay;
    }

    public enum Outcome { REPORTED, ALREADY_REPORTED }

    public static class TooManyReportsException extends RuntimeException {
        public TooManyReportsException() {
            super("too many reports today");
        }
    }

    /**
     * Meldet ein Event. NoSuchElementException, wenn es das Event nicht (mehr sichtbar) gibt;
     * IllegalArgumentException beim eigenen Event oder ohne Grund; TooManyReportsException bei zu vielen Meldungen.
     */
    public Outcome report(String reporterId, String eventId, ReportReason reason) {
        if (reason == null) {
            throw new IllegalArgumentException("a reason is required");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        CapoEvent event = eventRepo.findById(eventId)
                .filter(e -> e.expiresAt().isAfter(now) && e.hiddenAt() == null)
                .orElseThrow(() -> new NoSuchElementException("event " + eventId + " not found"));
        if (reporterId.equals(event.creatorId())) {
            throw new IllegalArgumentException("cannot report own event");
        }

        String id = eventId + ":" + reporterId;
        if (reportRepo.existsById(id)) {
            return Outcome.ALREADY_REPORTED;
        }
        if (reportRepo.countByReporterIdAndCreatedAtAfter(reporterId, now.minusDays(1)) >= maxPerDay) {
            throw new TooManyReportsException();
        }
        reportRepo.save(new EventReport(id, eventId, reporterId, reason, now));

        if (reportRepo.countByEventId(eventId) >= hideAfter) {
            eventRepo.save(event.withHiddenAt(now));
            notificationService.notifyCreator(event, NotificationType.EVENT_HIDDEN);
        }
        return Outcome.REPORTED;
    }
}
