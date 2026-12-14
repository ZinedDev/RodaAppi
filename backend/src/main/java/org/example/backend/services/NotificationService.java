package org.example.backend.services;

import org.example.backend.enums.NotificationType;
import org.example.backend.models.BookmarkContainer;
import org.example.backend.models.CapoEvent;
import org.example.backend.models.Notification;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.example.backend.repositories.NotificationRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

// Hinweise in der App für Nutzer, die ein Event gemerkt haben. Es werden keine E-Mails verschickt.
@Service
public class NotificationService {

    private final NotificationRepository notificationRepo;
    private final BookmarkContainerRepository bookmarkContainerRepo;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepo, BookmarkContainerRepository bookmarkContainerRepo, Clock clock) {
        this.notificationRepo = notificationRepo;
        this.bookmarkContainerRepo = bookmarkContainerRepo;
        this.clock = clock;
    }

    // Jeder, der das Event gemerkt hat, bekommt einen Hinweis; der Ersteller selbst nicht.
    public void notifyBookmarkers(CapoEvent event, NotificationType type) {
        List<BookmarkContainer> containers = bookmarkContainerRepo.findAllByBookmarkedIdsContaining(List.of(event.id()));
        LocalDateTime now = LocalDateTime.now(clock);

        for (BookmarkContainer container : containers) {
            String userId = container.id();
            if (userId.equals(event.creatorId())) {
                continue;
            }
            // mehrere Änderungen hintereinander ergeben nur einen ungelesenen Hinweis
            if (notificationRepo.existsByUserIdAndEventIdAndTypeAndReadFalse(userId, event.id(), type)) {
                continue;
            }
            notificationRepo.save(new Notification(UUID.randomUUID().toString(), userId, type, event.id(), event.eventTitle(), now, false));
        }
    }

    public List<Notification> getForUser(String userId) {
        return notificationRepo.findTop50ByUserIdOrderByCreatedAtDesc(userId);
    }

    public void markAllRead(String userId) {
        List<Notification> unread = notificationRepo.findAllByUserIdAndReadFalse(userId);
        notificationRepo.saveAll(unread.stream().map(notification -> notification.withRead(true)).toList());
    }

    public void deleteAllForUser(String userId) {
        notificationRepo.deleteAllByUserId(userId);
    }
}
