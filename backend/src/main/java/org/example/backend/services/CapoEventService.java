package org.example.backend.services;

import org.example.backend.dto.CapoEventDto;
import org.example.backend.dto.CapoEventRegDto;
import org.example.backend.dto.EventLimitsDto;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.enums.NotificationType;
import org.example.backend.models.CapoEvent;
import org.example.backend.moderation.ContentChecker;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.repositories.EventReportRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
public class CapoEventService {

    // Grenzen gegen versehentliche oder absichtliche Massen-Einträge
    static final int MAX_DATES_PER_EVENT = 60;
    static final int MAX_EVENT_DURATION_DAYS = 31;
    static final int MAX_DAYS_IN_FUTURE = 3 * 365;
    // so viele laufende Events darf ein Nutzer gleichzeitig haben (eine Serie zählt als ein Event)
    public static final int MAX_ACTIVE_RODAS_PER_USER = 2;
    public static final int MAX_ACTIVE_WORKSHOPS_PER_USER = 1;

    private final CapoEventRepository capoEventRepo;
    private final BookmarkCleanupService bookmarkCleanupService;
    private final NotificationService notificationService;
    private final EventImageService imageService;
    private final AppUserService appUserService;
    private final ContentChecker contentChecker;
    private final EventReportRepository reportRepo;
    private final Clock clock;

    // Sperren pro Person, damit parallele Anfragen das Limit nicht überspringen
    private final UserLocks userLocks = new UserLocks();

    private <T> T withUserLock(String userId, Supplier<T> action) {
        return userLocks.with(userId, action);
    }

    public CapoEventService(CapoEventRepository repo, BookmarkCleanupService bookmarkCleanupService,
                            NotificationService notificationService, EventImageService imageService,
                            AppUserService appUserService, ContentChecker contentChecker,
                            EventReportRepository reportRepo, Clock clock) {
        this.capoEventRepo = repo;
        this.bookmarkCleanupService = bookmarkCleanupService;
        this.notificationService = notificationService;
        this.imageService = imageService;
        this.appUserService = appUserService;
        this.contentChecker = contentChecker;
        this.reportRepo = reportRepo;
        this.clock = clock;
    }

    // die geprüften Zeit-Angaben eines Events
    record Schedule(List<LocalDate> dates, LocalTime startTime, LocalDate endDate, LocalDateTime expiresAt) {
    }

    String createId() {
        return UUID.randomUUID().toString();
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    // viewerId: ID der eingeloggten Person (aus dem Login) oder null
    public CapoEventDto toDto(CapoEvent event, String viewerId) {
        return CapoEventDto.from(event, now(), viewerId, appUserService.usernameOf(event.creatorId()));
    }

    public List<CapoEventDto> toDtos(List<CapoEvent> events, String viewerId) {
        LocalDateTime now = now();
        // Nutzernamen aller Ersteller mit einer Datenbank-Abfrage holen; so sieht man immer den aktuellen Namen
        Map<String, String> names = appUserService.usernamesOf(
                events.stream().map(CapoEvent::creatorId).filter(Objects::nonNull).collect(Collectors.toSet()));
        return events.stream().map(event -> CapoEventDto.from(event, now, viewerId, names.get(event.creatorId()))).toList();
    }

    // höchstens so viele Events pro Seite der Event-Liste
    public static final int MAX_PAGE_SIZE = 50;

    // Seite der Event-Liste, neueste zuerst; size wird auf 1 bis MAX_PAGE_SIZE begrenzt
    public List<CapoEvent> getPage(int page, int size) {
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        int safePage = Math.clamp(page, 0, 10_000);
        return capoEventRepo.findAllByExpiresAtAfterAndHiddenAtIsNull(now(),
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("_id"))));
    }

    // ausgeblendete Events sieht nur die Person, die sie angelegt hat
    public CapoEvent getById(String id, String viewerId) {
        LocalDateTime now = now();
        return capoEventRepo.findById(id)
                .filter(event -> event.expiresAt().isAfter(now))
                .filter(event -> event.hiddenAt() == null || event.creatorId().equals(viewerId))
                .orElse(null);
    }

    /**
     * Prüft und ordnet die Zeit-Angaben aus dem Formular.
     * alreadyPlanned: Termine, die das Event schon hatte; nur sie dürfen in der Vergangenheit liegen.
     */
    Schedule validateSchedule(CapoEventRegDto regDto, Collection<LocalDate> alreadyPlanned) {

        if (regDto.eventType() == null) {
            throw new IllegalArgumentException("eventType is required");
        }
        if (regDto.dates() == null || regDto.dates().isEmpty() || regDto.dates().stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("at least one date is required");
        }

        List<LocalDate> dates = regDto.dates().stream().distinct().sorted().toList();
        if (dates.size() > MAX_DATES_PER_EVENT) {
            throw new IllegalArgumentException("an event cannot have more than " + MAX_DATES_PER_EVENT + " dates");
        }

        LocalDate today = LocalDate.now(clock);
        for (LocalDate date : dates) {
            if (date.isBefore(today) && !alreadyPlanned.contains(date)) {
                throw new IllegalArgumentException("new dates cannot be in the past");
            }
            if (date.isAfter(today.plusDays(MAX_DAYS_IN_FUTURE))) {
                throw new IllegalArgumentException("dates cannot be more than " + MAX_DAYS_IN_FUTURE + " days in the future");
            }
        }

        // Rodas und Workshops beginnen zu einer Uhrzeit (beim Workshop gilt sie für den ersten Tag)
        if (regDto.startTime() == null) {
            throw new IllegalArgumentException("an event needs a start time");
        }
        LocalTime startTime = regDto.startTime().withSecond(0).withNano(0);
        LocalDate endDate = null;

        if (regDto.eventType() == CapoEventEnumType.WORKSHOP) {
            // ein Workshop ist immer ein Einzel-Event, kann aber über mehrere Tage gehen
            if (dates.size() > 1) {
                throw new IllegalArgumentException("a workshop cannot be a series");
            }
            if (regDto.endDate() != null && !regDto.endDate().equals(dates.getFirst())) {
                if (regDto.endDate().isBefore(dates.getFirst())) {
                    throw new IllegalArgumentException("endDate cannot be before the start date");
                }
                if (regDto.endDate().isAfter(dates.getFirst().plusDays(MAX_EVENT_DURATION_DAYS))) {
                    throw new IllegalArgumentException("an event cannot last longer than " + MAX_EVENT_DURATION_DAYS + " days");
                }
                endDate = regDto.endDate();
            }
        }

        LocalDateTime expiresAt = EventSchedule.expiresAt(regDto.eventType(), dates, startTime, endDate);
        if (!expiresAt.isAfter(now())) {
            throw new IllegalArgumentException("the event would already be over");
        }

        return new Schedule(dates, startTime, endDate, expiresAt);
    }

    // Wie viele noch laufende Events (nicht beendet) der Nutzer von jeder Art hat; ignoredEventId zählt nicht mit
    private long countActive(String userId, CapoEventEnumType type, String ignoredEventId) {
        LocalDateTime now = now();
        return capoEventRepo.findAllByCreatorId(userId).stream()
                .filter(event -> event.eventType() == type)
                .filter(event -> !event.id().equals(ignoredEventId))
                .filter(event -> !EventSchedule.isOver(event, now))
                .count();
    }

    private void checkActiveLimit(String userId, CapoEventEnumType type, String ignoredEventId) {
        int max = type == CapoEventEnumType.WORKSHOP ? MAX_ACTIVE_WORKSHOPS_PER_USER : MAX_ACTIVE_RODAS_PER_USER;
        if (countActive(userId, type, ignoredEventId) >= max) {
            throw new ActiveLimitExceededException("cannot have more than " + max + " active events of type " + type);
        }
    }

    public EventLimitsDto getLimits(String userId) {
        return new EventLimitsDto(
                (int) countActive(userId, CapoEventEnumType.RODA, null), MAX_ACTIVE_RODAS_PER_USER,
                (int) countActive(userId, CapoEventEnumType.WORKSHOP, null), MAX_ACTIVE_WORKSHOPS_PER_USER);
    }

    // ein Bild muss vorher vom selben Nutzer hochgeladen worden sein; fremde Links gibt es nicht
    private void checkThumbnail(String thumbnail, String userId) {
        if (!imageService.isUsableBy(thumbnail, userId)) {
            throw new IllegalArgumentException("thumbnail must be an image uploaded by the same user");
        }
    }

    // userId kommt aus dem Login, nie aus dem Formular
    public CapoEvent createCapoEvent(String userId, CapoEventRegDto regDto) {

        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("cannot create an event without a user");
        }
        if (regDto == null) {
            throw new IllegalArgumentException("cannot create an event without data");
        }

        Schedule schedule = validateSchedule(regDto, List.of());
        checkThumbnail(regDto.thumbnail(), userId);
        // keine Schimpfwörter, kein Spam (wirft ContentRejectedException)
        contentChecker.check(regDto);

        LocalDateTime now = now();
        CapoEvent newEvent = new CapoEvent(
                createId(), userId,
                regDto.eventTitle(), regDto.eventDescription(), regDto.thumbnail(), regDto.locationData(),
                regDto.eventType(), schedule.dates(), schedule.startTime(), schedule.endDate(), schedule.expiresAt(),
                now, null);

        // Ein Event, das beim Anlegen schon vorbei ist, würde nicht zum Limit zählen
        // und könnte danach per Bearbeiten in die Zukunft verlegt werden. Darum gar nicht erst annehmen.
        if (EventSchedule.isOver(newEvent, now)) {
            throw new IllegalArgumentException("the event would already be over");
        }

        return withUserLock(userId, () -> {
            checkActiveLimit(userId, regDto.eventType(), null);
            return capoEventRepo.save(newEvent);
        });
    }

    // Ändert das ganze Event samt Terminliste. Wer es gemerkt hat, bekommt einen Hinweis.
    public CapoEvent updateCapoEvent(String userId, String eventId, CapoEventRegDto regDto) {

        if (regDto == null) {
            throw new IllegalArgumentException("cannot update an event without data");
        }

        CapoEvent updated = withUserLock(userId, () -> {
            CapoEvent existing = capoEventRepo.findByIdAndCreatorId(eventId, userId)
                    .orElseThrow(() -> new NoSuchElementException("cannot find event " + eventId + " of user " + userId));

            Schedule schedule = validateSchedule(regDto, existing.dates());
            contentChecker.check(regDto);
            if (!Objects.equals(regDto.thumbnail(), existing.thumbnail())) {
                checkThumbnail(regDto.thumbnail(), userId);
            }

            CapoEvent changed = existing
                    .withEventTitle(regDto.eventTitle())
                    .withEventDescription(regDto.eventDescription())
                    .withThumbnail(regDto.thumbnail())
                    .withLocationData(regDto.locationData())
                    .withEventType(regDto.eventType())
                    .withDates(schedule.dates())
                    .withStartTime(schedule.startTime())
                    .withEndDate(schedule.endDate())
                    .withExpiresAt(schedule.expiresAt())
                    // nach Meldungen ausgeblendet: die überarbeitete Fassung ist geprüft und wieder sichtbar
                    .withHiddenAt(null);

            // Limit bei jeder Änderung prüfen, nach der das Event (wieder) läuft, nicht nur beim Typ-Wechsel.
            // Sonst ließe sich ein beendetes Event per Bearbeiten wiederbeleben, ohne dass das Limit greift.
            if (!EventSchedule.isOver(changed, now())) {
                checkActiveLimit(userId, regDto.eventType(), existing.id());
            }

            if (existing.hiddenAt() != null) {
                // überarbeitet: alte Meldungen verfallen, für erneutes Ausblenden braucht es neue
                reportRepo.deleteAllByEventIdIn(List.of(existing.id()));
            }
            return capoEventRepo.save(changed);
        });

        notificationService.notifyBookmarkers(updated, NotificationType.EVENT_CHANGED);
        return updated;
    }

    // Löscht das ganze Event. Wer es gemerkt hat, bekommt einen Hinweis; danach verschwindet es aus allen Favoriten.
    public void deleteById(String userId, String eventId) {

        CapoEvent existing = capoEventRepo.findByIdAndCreatorId(eventId, userId)
                .orElseThrow(() -> new NoSuchElementException("cannot find event " + eventId + " of user " + userId));

        notificationService.notifyBookmarkers(existing, NotificationType.EVENT_DELETED);
        capoEventRepo.deleteById(existing.id());
        reportRepo.deleteAllByEventIdIn(List.of(existing.id()));
        bookmarkCleanupService.removeEventIdsFromAllBookmarkLists(List.of(existing.id()));
    }
}
