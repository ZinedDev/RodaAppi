package org.example.backend.services;

import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.repositories.EventReportRepository;
import org.example.backend.repositories.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

// Räumt regelmäßig auf: streicht vergangene Termine und löscht Events, deren letzter Termin 24 Stunden vorbei ist.
// Dabei wird niemand benachrichtigt. Die Suche blendet abgelaufene Events ohnehin sofort aus,
// auch wenn der Server geschlafen hat und das Aufräumen später läuft.
// Jeder Schritt arbeitet in kleinen Portionen und ist einzeln abgesichert: Geht einer schief,
// laufen die anderen trotzdem, und beim nächsten Mal wird es erneut versucht.
@Service
public class EventExpiryService {

    private static final Logger LOG = LoggerFactory.getLogger(EventExpiryService.class);

    static final int NOTIFICATION_DAYS_TO_KEEP = 30;
    static final int BATCH_SIZE = 200;

    private final CapoEventRepository capoEventRepo;
    private final BookmarkCleanupService bookmarkCleanupService;
    private final NotificationRepository notificationRepo;
    private final EventImageService imageService;
    private final MongoTemplate mongoTemplate;
    private final EventReportRepository reportRepo;
    private final Clock clock;

    public EventExpiryService(CapoEventRepository capoEventRepo, BookmarkCleanupService bookmarkCleanupService,
                              NotificationRepository notificationRepo, EventImageService imageService,
                              MongoTemplate mongoTemplate, EventReportRepository reportRepo, Clock clock) {
        this.imageService = imageService;
        this.capoEventRepo = capoEventRepo;
        this.bookmarkCleanupService = bookmarkCleanupService;
        this.notificationRepo = notificationRepo;
        this.mongoTemplate = mongoTemplate;
        this.reportRepo = reportRepo;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "${app.cleanup.initial-delay:PT20S}", fixedDelayString = "${app.cleanup.interval:PT10M}")
    public void cleanUp() {
        LocalDateTime now = LocalDateTime.now(clock);

        safely("delete expired events", () -> deleteExpiredEvents(now));
        safely("remove past dates", () -> removePastDates(now));
        safely("delete old notifications", () -> notificationRepo.deleteAllByCreatedAtBefore(now.minusDays(NOTIFICATION_DAYS_TO_KEEP)));
        safely("delete unused images", imageService::deleteUnused);
    }

    private void safely(String step, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            LOG.warn("cleanup step '{}' failed, will retry next time", step, e);
        }
    }

    // 1) Events löschen, deren letzter Termin seit 24 Stunden vorbei ist, auch aus allen Favoriten (in Portionen)
    private void deleteExpiredEvents(LocalDateTime now) {
        Query expired = new Query(Criteria.where("expiresAt").lte(now)).limit(BATCH_SIZE);
        expired.fields().include("_id");
        while (true) {
            List<String> ids = mongoTemplate.find(expired, CapoEvent.class).stream().map(CapoEvent::id).toList();
            if (ids.isEmpty()) {
                return;
            }
            capoEventRepo.deleteAllById(ids);
            bookmarkCleanupService.removeEventIdsFromAllBookmarkLists(ids);
            reportRepo.deleteAllByEventIdIn(ids);
            if (ids.size() < BATCH_SIZE) {
                return;
            }
        }
    }

    // 2) bei Serien die vergangenen Termine aus der Liste streichen (Event für Event, ohne alles auf einmal zu laden)
    private void removePastDates(LocalDateTime now) {
        Query withPastDates = new Query(Criteria.where("dates").lt(LocalDate.now(clock)));
        List<CapoEvent> changed = new ArrayList<>();
        try (Stream<CapoEvent> events = mongoTemplate.stream(withPastDates, CapoEvent.class)) {
            events.forEach(event -> {
                List<LocalDate> remaining = EventSchedule.remainingDates(event, now);
                if (!remaining.isEmpty() && remaining.size() < event.dates().size()) {
                    changed.add(event.withDates(remaining));
                }
                if (changed.size() >= BATCH_SIZE) {
                    capoEventRepo.saveAll(changed);
                    changed.clear();
                }
            });
        }
        if (!changed.isEmpty()) {
            capoEventRepo.saveAll(changed);
        }
    }
}
