package org.example.backend.services;

import org.example.backend.dto.CapoEventFilterDto;
import org.example.backend.models.BookmarkContainer;
import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

@Service
public class CapoEventFilterService {

    // Obergrenze für die Vorauswahl aus der Datenbank; die Termine werden danach im Server geprüft
    static final int MAX_CANDIDATES = 5000;

    private final BookmarkContainerRepository bookmarkRepository;
    private final MongoTemplate mongoTemplate;
    private final Clock clock;

    public CapoEventFilterService(MongoTemplate mongoTemplate, BookmarkContainerRepository bookmarkRepository, Clock clock) {
        this.mongoTemplate = mongoTemplate;
        this.bookmarkRepository = bookmarkRepository;
        this.clock = clock;
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    public List<CapoEvent> filter(CapoEventFilterDto dto, String currentUserId) {

        if (dto == null) {
            throw new IllegalArgumentException("filter must not be null");
        }

        Query query = new Query();

        boolean wantsDashboard = Boolean.TRUE.equals(dto.isDashboardContent());
        boolean wantsBookmarks = Boolean.TRUE.equals(dto.bookmarkedOnly());
        boolean isLoggedIn = hasText(currentUserId);

        // Dashboard und Favoriten nur für den eingeloggten Nutzer selbst; dto.creatorId wird ignoriert
        if ((wantsDashboard || wantsBookmarks) && !isLoggedIn) {
            return Collections.emptyList();
        }

        if (wantsDashboard) {
            query.addCriteria(Criteria.where("creatorId").is(currentUserId));
        }

        if (wantsBookmarks) {
            List<String> bookmarkedIds = bookmarkRepository.findById(currentUserId)
                    .map(BookmarkContainer::bookmarkedIds)
                    .orElse(Collections.emptyList());
            query.addCriteria(Criteria.where("_id").in(bookmarkedIds));
        }

        if (hasText(dto.country())) {
            query.addCriteria(Criteria.where("locationData.country").is(dto.country()));
        }
        if (hasText(dto.state())) {
            query.addCriteria(Criteria.where("locationData.state").is(dto.state()));
        }
        if (hasText(dto.city())) {
            query.addCriteria(Criteria.where("locationData.city").is(dto.city()));
        }

        if (dto.eventType() != null) {
            query.addCriteria(Criteria.where("eventType").is(dto.eventType()));
        }

        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();

        LocalDate from = dto.startsAfter() == null ? null : dto.startsAfter().toLocalDate();
        LocalDate to = dto.startsBefore() == null ? null : dto.startsBefore().toLocalDate();

        Integer upcomingDays = dto.upcomingDays();
        if (upcomingDays != null && upcomingDays > 0) {
            // ab gestern, damit gerade vergangene Events (ausgegraut, bis zu 24 Stunden) noch zu finden sind
            LocalDate windowStart = today.minusDays(1);
            LocalDate windowEnd = today.plusDays(upcomingDays);

            if (from == null || windowStart.isAfter(from)) {
                from = windowStart;
            }
            if (to == null || windowEnd.isBefore(to)) {
                to = windowEnd;
            }
        }

        if (from != null && to != null && to.isBefore(from)) {
            throw new IllegalArgumentException("startsBefore cannot be before startsAfter");
        }

        // abgelaufene Events nie zeigen, auch wenn das Aufräumen noch nicht gelaufen ist
        LocalDateTime notExpiredBefore = from != null && from.atStartOfDay().isAfter(now) ? from.atStartOfDay() : now;
        query.addCriteria(Criteria.where("expiresAt").gt(notExpiredBefore));
        query.limit(MAX_CANDIDATES);

        final LocalDate rangeStart = from;
        final LocalDate rangeEnd = to;

        Comparator<CapoEvent> order = Boolean.TRUE.equals(dto.recentOnly())
                ? Comparator.comparing(CapoEvent::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                // schon beendete (ausgegraute) Events ans Ende, sonst nach dem nächsten Termin
                : Comparator.comparing((CapoEvent event) -> EventSchedule.isOver(event, now))
                        .thenComparing((CapoEvent event) -> EventSchedule.nextDate(event, now))
                        .thenComparing(CapoEvent::startTime, Comparator.nullsFirst(Comparator.<LocalTime>naturalOrder()));

        int limit = dto.limit() == null ? 20 : dto.limit();
        if (limit != 10 && limit != 20 && limit != 30) {
            limit = 20;
        }

        return mongoTemplate.find(query, CapoEvent.class).stream()
                .filter(event -> hasDateInRange(event, rangeStart, rangeEnd, now))
                .sorted(order)
                .limit(limit)
                .toList();
    }

    // true, wenn mindestens ein noch nicht gestrichener Termin in den Zeitraum fällt (mehrtägige Workshops zählen mit jedem Tag)
    private boolean hasDateInRange(CapoEvent event, LocalDate from, LocalDate to, LocalDateTime now) {
        return EventSchedule.remainingDates(event, now).stream().anyMatch(date ->
                (to == null || !date.isAfter(to))
                        && (from == null || !EventSchedule.lastDayOf(event, date).isBefore(from)));
    }
}
