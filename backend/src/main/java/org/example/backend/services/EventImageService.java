package org.example.backend.services;

import org.example.backend.models.CapoEvent;
import org.example.backend.models.EventImage;
import org.example.backend.repositories.EventImageRepository;
import org.example.backend.services.ImageRejectedException.Reason;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Event-Bilder liegen in der eigenen Datenbank. Damit das die kostenlosen Grenzen nicht sprengt:
 * - der Browser verkleinert jedes Bild vor dem Hochladen (dabei verschwinden auch Kamera- und Ortsdaten),
 * - der Server nimmt nur kleine JPEG-Dateien an,
 * - pro Nutzer und insgesamt gibt es eine Obergrenze; dazu dürfen pro Nutzer nur wenige Bilder
 *   gleichzeitig "herumliegen", die zu keinem Event gehören,
 * - Bilder, die zu keinem Event (mehr) gehören, werden nach wenigen Stunden gelöscht.
 */
@Service
public class EventImageService {

    public static final String PATH_PREFIX = "/api/images/";
    public static final String PATH_REGEX = "^/api/images/[0-9a-f]{32}$";

    static final int MAX_BYTES = 300 * 1024;
    static final int MAX_SMALL_BYTES = 100 * 1024;
    // ein Nutzer hat höchstens 3 laufende Events (2 Rodas, 1 Workshop), also höchstens 3 benutzte Bilder
    static final int MAX_IMAGES_PER_USER = 8;
    // hochgeladen, aber (noch) keinem Event zugeordnet, z. B. beim Ausprobieren im Formular
    static final int MAX_UNUSED_IMAGES_PER_USER = 5;
    static final int MAX_IMAGES_TOTAL = 1000;
    static final int HOURS_TO_KEEP_UNUSED = 3;

    private static final Pattern PATH = Pattern.compile("^/api/images/([0-9a-f]{32})$");

    private final EventImageRepository imageRepo;
    private final MongoTemplate mongoTemplate;
    private final Clock clock;
    // Zählen und Speichern für eine Person nie gleichzeitig doppelt (sonst überspringen parallele Uploads das Limit)
    private final UserLocks userLocks = new UserLocks();

    public EventImageService(EventImageRepository imageRepo, MongoTemplate mongoTemplate, Clock clock) {
        this.imageRepo = imageRepo;
        this.mongoTemplate = mongoTemplate;
        this.clock = clock;
    }

    // JPEG-Dateien beginnen immer mit FF D8 FF
    static boolean isJpeg(byte[] bytes) {
        return bytes != null && bytes.length > 3
                && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
    }

    // Speichert ein Bild und gibt die Adresse zurück, die im Event als thumbnail steht
    public String store(String userId, byte[] data, byte[] smallData) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("cannot store an image without a user");
        }
        if (!isJpeg(data) || !isJpeg(smallData)) {
            throw new ImageRejectedException(Reason.NOT_AN_IMAGE);
        }
        if (data.length > MAX_BYTES || smallData.length > MAX_SMALL_BYTES) {
            throw new ImageRejectedException(Reason.TOO_LARGE);
        }

        return userLocks.with(userId, () -> {
            checkLimits(userId);
            String id = UUID.randomUUID().toString().replace("-", "");
            imageRepo.save(new EventImage(id, userId, data, smallData, LocalDateTime.now(clock)));
            return PATH_PREFIX + id;
        });
    }

    private void checkLimits(String userId) {
        if (imageRepo.countByOwnerId(userId) >= MAX_IMAGES_PER_USER) {
            throw new ImageRejectedException(Reason.USER_LIMIT);
        }
        if (countUnused(userId) >= MAX_UNUSED_IMAGES_PER_USER) {
            throw new ImageRejectedException(Reason.USER_LIMIT);
        }
        if (imageRepo.count() >= MAX_IMAGES_TOTAL) {
            throw new ImageRejectedException(Reason.STORAGE_FULL);
        }
    }

    // wie viele Bilder der Nutzer hochgeladen hat, die in keinem seiner Events stecken
    private long countUnused(String userId) {
        Query ownEvents = new Query(Criteria.where("creatorId").is(userId));
        Set<String> used = new HashSet<>(mongoTemplate.findDistinct(ownEvents, "thumbnail", CapoEvent.class, String.class));

        Query ownImages = new Query(Criteria.where("ownerId").is(userId));
        ownImages.fields().include("_id");
        return mongoTemplate.find(ownImages, EventImage.class).stream()
                .filter(image -> !used.contains(PATH_PREFIX + image.id()))
                .count();
    }

    // Die Bytes eines Bildes in der gewünschten Größe; null, wenn es das Bild nicht gibt
    public byte[] load(String id, boolean small) {
        if (id == null || !id.matches("[0-9a-f]{32}")) {
            return null;
        }
        Query query = new Query(Criteria.where("_id").is(id));
        // nur die gewünschte Größe aus der Datenbank holen
        query.fields().include(small ? "smallData" : "data");
        EventImage image = mongoTemplate.findOne(query, EventImage.class);
        if (image == null) {
            return null;
        }
        return small ? image.smallData() : image.data();
    }

    // true, wenn thumbnail leer ist oder auf ein eigenes hochgeladenes Bild zeigt
    public boolean isUsableBy(String thumbnail, String userId) {
        if (thumbnail == null || thumbnail.isEmpty()) {
            return true;
        }
        Matcher matcher = PATH.matcher(thumbnail);
        return matcher.matches() && imageRepo.existsByIdAndOwnerId(matcher.group(1), userId);
    }

    // Löscht Bilder, die seit ein paar Stunden zu keinem Event gehören (Event gelöscht, abgelaufen, Bild getauscht oder nie benutzt)
    public int deleteUnused() {
        Set<String> used = new HashSet<>(mongoTemplate.findDistinct(new Query(), "thumbnail", CapoEvent.class, String.class));

        Query oldEnough = new Query(Criteria.where("createdAt").lt(LocalDateTime.now(clock).minusHours(HOURS_TO_KEEP_UNUSED)));
        oldEnough.fields().include("_id");
        List<String> unused = mongoTemplate.find(oldEnough, EventImage.class).stream()
                .map(EventImage::id)
                .filter(id -> !used.contains(PATH_PREFIX + id))
                .toList();

        if (!unused.isEmpty()) {
            imageRepo.deleteAllById(unused);
        }
        return unused.size();
    }
}
