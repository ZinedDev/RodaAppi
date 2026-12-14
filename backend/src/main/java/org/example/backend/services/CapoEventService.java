package org.example.backend.services;

import org.example.backend.dto.CapoEventDto;
import org.example.backend.dto.CapoEventRegDto;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.enums.NotificationType;
import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.CapoEventRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;

@Service
public class CapoEventService {

    // Grenzen gegen versehentliche oder absichtliche Massen-Einträge
    static final int MAX_DATES_PER_EVENT = 60;
    static final int MAX_EVENT_DURATION_DAYS = 31;
    static final int MAX_DAYS_IN_FUTURE = 3 * 365;
    static final int MAX_NEW_EVENTS_PER_USER_PER_DAY = 20;

    private final CapoEventRepository capoEventRepo;
    private final BookmarkCleanupService bookmarkCleanupService;
    private final NotificationService notificationService;
    private final Clock clock;

    public CapoEventService(CapoEventRepository repo, BookmarkCleanupService bookmarkCleanupService,
                            NotificationService notificationService, Clock clock) {
        this.capoEventRepo = repo;
        this.bookmarkCleanupService = bookmarkCleanupService;
        this.notificationService = notificationService;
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

    public CapoEventDto toDto(CapoEvent event) {
        return CapoEventDto.from(event, now());
    }

    public List<CapoEventDto> toDtos(List<CapoEvent> events) {
        LocalDateTime now = now();
        return events.stream().map(event -> CapoEventDto.from(event, now)).toList();
    }

    public List<CapoEvent> getAll() {
        return capoEventRepo.findAllByExpiresAtAfter(now());
    }

    public CapoEvent getById(String id) {
        LocalDateTime now = now();
        return capoEventRepo.findById(id).filter(event -> event.expiresAt().isAfter(now)).orElse(null);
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

        LocalTime startTime = null;
        LocalDate endDate = null;

        if (regDto.eventType() == CapoEventEnumType.RODA) {
            // Rodas haben eine Uhrzeit, aber kein Ende
            if (regDto.startTime() == null) {
                throw new IllegalArgumentException("a roda needs a start time");
            }
            startTime = regDto.startTime().withSecond(0).withNano(0);
        } else if (regDto.endDate() != null && !regDto.endDate().equals(dates.getFirst())) {
            // Workshops haben keine Uhrzeit; ein Enddatum gibt es nur beim Einzel-Termin
            if (dates.size() > 1) {
                throw new IllegalArgumentException("an end date is only possible for a single date");
            }
            if (regDto.endDate().isBefore(dates.getFirst())) {
                throw new IllegalArgumentException("endDate cannot be before the start date");
            }
            if (regDto.endDate().isAfter(dates.getFirst().plusDays(MAX_EVENT_DURATION_DAYS))) {
                throw new IllegalArgumentException("an event cannot last longer than " + MAX_EVENT_DURATION_DAYS + " days");
            }
            endDate = regDto.endDate();
        }

        LocalDateTime expiresAt = EventSchedule.expiresAt(regDto.eventType(), dates, startTime, endDate);
        if (!expiresAt.isAfter(now())) {
            throw new IllegalArgumentException("the event would already be over");
        }

        return new Schedule(dates, startTime, endDate, expiresAt);
    }

    // userId und userName kommen aus dem Login, nie aus dem Formular
    public CapoEvent createCapoEvent(String userId, String userName, CapoEventRegDto regDto) {

        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("cannot create an event without a user");
        }
        if (regDto == null) {
            throw new IllegalArgumentException("cannot create an event without data");
        }

        Schedule schedule = validateSchedule(regDto, List.of());

        LocalDateTime now = now();
        long createdToday = capoEventRepo.countByCreatorIdAndCreatedAtAfter(userId, now.minusDays(1));
        if (createdToday >= MAX_NEW_EVENTS_PER_USER_PER_DAY) {
            throw new CreationLimitExceededException("cannot create more than " + MAX_NEW_EVENTS_PER_USER_PER_DAY + " events per day");
        }

        return capoEventRepo.save(new CapoEvent(
                createId(), userId, userName,
                regDto.eventTitle(), regDto.eventDescription(), regDto.thumbnail(), regDto.locationData(),
                regDto.eventType(), schedule.dates(), schedule.startTime(), schedule.endDate(), schedule.expiresAt(),
                now));
    }

    // Ändert das ganze Event samt Terminliste. Wer es gemerkt hat, bekommt einen Hinweis.
    public CapoEvent updateCapoEvent(String userId, String eventId, CapoEventRegDto regDto) {

        if (regDto == null) {
            throw new IllegalArgumentException("cannot update an event without data");
        }

        CapoEvent existing = capoEventRepo.findByIdAndCreatorId(eventId, userId)
                .orElseThrow(() -> new NoSuchElementException("cannot find event " + eventId + " of user " + userId));

        Schedule schedule = validateSchedule(regDto, existing.dates());

        CapoEvent updated = capoEventRepo.save(existing
                .withEventTitle(regDto.eventTitle())
                .withEventDescription(regDto.eventDescription())
                .withThumbnail(regDto.thumbnail())
                .withLocationData(regDto.locationData())
                .withEventType(regDto.eventType())
                .withDates(schedule.dates())
                .withStartTime(schedule.startTime())
                .withEndDate(schedule.endDate())
                .withExpiresAt(schedule.expiresAt()));

        notificationService.notifyBookmarkers(updated, NotificationType.EVENT_CHANGED);
        return updated;
    }

    // Löscht das ganze Event. Wer es gemerkt hat, bekommt einen Hinweis; danach verschwindet es aus allen Favoriten.
    public void deleteById(String userId, String eventId) {

        CapoEvent existing = capoEventRepo.findByIdAndCreatorId(eventId, userId)
                .orElseThrow(() -> new NoSuchElementException("cannot find event " + eventId + " of user " + userId));

        notificationService.notifyBookmarkers(existing, NotificationType.EVENT_DELETED);
        capoEventRepo.deleteById(existing.id());
        bookmarkCleanupService.removeEventIdsFromAllBookmarkLists(List.of(existing.id()));
    }
}
