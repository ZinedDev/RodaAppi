package org.example.backend.services;

import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.repositories.NotificationRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// Räumt regelmäßig auf: streicht vergangene Termine und löscht Events, deren letzter Termin 24 Stunden vorbei ist.
// Dabei wird niemand benachrichtigt. Die Suche blendet abgelaufene Events ohnehin sofort aus,
// auch wenn der Server geschlafen hat und das Aufräumen später läuft.
@Service
public class EventExpiryService {

    static final int NOTIFICATION_DAYS_TO_KEEP = 30;

    private final CapoEventRepository capoEventRepo;
    private final BookmarkCleanupService bookmarkCleanupService;
    private final NotificationRepository notificationRepo;
    private final EventImageService imageService;
    private final Clock clock;

    public EventExpiryService(CapoEventRepository capoEventRepo, BookmarkCleanupService bookmarkCleanupService,
                              NotificationRepository notificationRepo, EventImageService imageService, Clock clock) {
        this.imageService = imageService;
        this.capoEventRepo = capoEventRepo;
        this.bookmarkCleanupService = bookmarkCleanupService;
        this.notificationRepo = notificationRepo;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "${app.cleanup.initial-delay:PT20S}", fixedDelayString = "${app.cleanup.interval:PT10M}")
    public void cleanUp() {
        LocalDateTime now = LocalDateTime.now(clock);

        // 1) Events löschen, deren letzter Termin seit 24 Stunden vorbei ist, auch aus allen Favoriten
        List<String> expiredIds = capoEventRepo.findAllByExpiresAtLessThanEqual(now).stream().map(CapoEvent::id).toList();
        if (!expiredIds.isEmpty()) {
            capoEventRepo.deleteAllById(expiredIds);
            bookmarkCleanupService.removeEventIdsFromAllBookmarkLists(expiredIds);
        }

        // 2) bei Serien die vergangenen Termine aus der Liste streichen
        for (CapoEvent event : capoEventRepo.findAllByDatesLessThan(LocalDate.now(clock))) {
            List<LocalDate> remaining = EventSchedule.remainingDates(event, now);
            if (!remaining.isEmpty() && remaining.size() < event.dates().size()) {
                capoEventRepo.save(event.withDates(remaining));
            }
        }

        // 3) alte Hinweise entfernen
        notificationRepo.deleteAllByCreatedAtBefore(now.minusDays(NOTIFICATION_DAYS_TO_KEEP));

        // 4) Bilder löschen, die zu keinem Event mehr gehören
        imageService.deleteUnused();
    }
}
