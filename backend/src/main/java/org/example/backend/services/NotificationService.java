package org.example.backend.services;

import org.bson.Document;
import org.example.backend.enums.NotificationType;
import org.example.backend.models.BookmarkContainer;
import org.example.backend.models.CapoEvent;
import org.example.backend.models.Notification;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.example.backend.repositories.NotificationRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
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
    private final MongoTemplate mongoTemplate;
    private final Clock clock;

    // so viele Hinweise behält jede Person höchstens; ältere werden gelöscht (Schutz gegen Zumüllen)
    static final int MAX_PER_USER = 50;

    public NotificationService(NotificationRepository notificationRepo, BookmarkContainerRepository bookmarkContainerRepo,
                               MongoTemplate mongoTemplate, Clock clock) {
        this.notificationRepo = notificationRepo;
        this.bookmarkContainerRepo = bookmarkContainerRepo;
        this.mongoTemplate = mongoTemplate;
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
            keepNewest(userId);
        }
    }

    // löscht alles über die neuesten MAX_PER_USER Hinweise hinaus
    private void keepNewest(String userId) {
        if (notificationRepo.countByUserId(userId) <= MAX_PER_USER) {
            return;
        }
        Query tooOld = new Query(Criteria.where("userId").is(userId))
                .with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .skip(MAX_PER_USER);
        tooOld.fields().include("_id");
        List<String> ids = mongoTemplate.find(tooOld, Document.class, mongoTemplate.getCollectionName(Notification.class)).stream()
                .map(document -> document.getString("_id"))
                .toList();
        if (!ids.isEmpty()) {
            notificationRepo.deleteAllById(ids);
        }
    }

    // Hinweis an die Person, die das Event angelegt hat (z. B. ausgeblendet nach Meldungen)
    public void notifyCreator(CapoEvent event, NotificationType type) {
        if (event.creatorId() == null) {
            return;
        }
        notificationRepo.save(new Notification(UUID.randomUUID().toString(), event.creatorId(), type, event.id(),
                event.eventTitle(), LocalDateTime.now(clock), false));
        keepNewest(event.creatorId());
    }

    public List<Notification> getForUser(String userId) {
        return notificationRepo.findTop50ByUserIdOrderByCreatedAtDesc(userId);
    }

    public void markAllRead(String userId) {
        // ein einziger Datenbank-Befehl statt jeden Hinweis einzeln zu laden und zu speichern
        mongoTemplate.updateMulti(new Query(Criteria.where("userId").is(userId).and("read").is(false)),
                new Update().set("read", true), Notification.class);
    }

    public void deleteAllForUser(String userId) {
        notificationRepo.deleteAllByUserId(userId);
    }
}
