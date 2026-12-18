package org.example.backend.services;

import org.example.backend.dto.CapoEventFilterDto;
import org.example.backend.models.BookmarkContainer;
import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

@Service
public class CapoEventFilterService {

    // so viel mehr Events als angezeigt werden holt die Suche aus der Datenbank; die Termine werden danach genau geprüft
    static final int CANDIDATE_FACTOR = 3;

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
        } else {
            // nach Meldungen ausgeblendete Events sieht nur die eigene Person in "meine Events"
            query.addCriteria(Criteria.where("hiddenAt").is(null));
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

        // Termin-Zeitraum schon in der Datenbank filtern: ein Termin liegt im Zeitraum,
        // oder ein mehrtägiger Workshop beginnt vorher und reicht hinein
        if (from != null || to != null) {
            Criteria dateInRange = new Criteria();
            if (from != null) {
                dateInRange = dateInRange.gte(from);
            }
            if (to != null) {
                dateInRange = dateInRange.lte(to);
            }
            Criteria anyDateInRange = Criteria.where("dates").elemMatch(dateInRange);
            if (from != null) {
                Criteria workshopReachesIn = Criteria.where("endDate").gte(from);
                if (to != null) {
                    workshopReachesIn = workshopReachesIn.and("dates").lte(to);
                }
                query.addCriteria(new Criteria().orOperator(anyDateInRange, workshopReachesIn));
            } else {
                query.addCriteria(anyDateInRange);
            }
        }

        final LocalDate rangeStart = from;
        final LocalDate rangeEnd = to;
        int limit = dto.limit() == null ? 20 : dto.limit();
        if (limit != 10 && limit != 20 && limit != 30) {
            limit = 20;
        }
        boolean recentOnly = Boolean.TRUE.equals(dto.recentOnly());

        // Sortieren und Begrenzen in der Datenbank. Etwas mehr holen als gebraucht, weil die genaue
        // Prüfung der Termine danach im Server passiert (z. B. heute schon vorbei, aber noch nicht gestrichen).
        Sort dbOrder = recentOnly
                ? Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("_id"))
                : Sort.by("dates").and(Sort.by("startTime")).and(Sort.by("_id"));
        int candidates = limit * CANDIDATE_FACTOR;

        // laufende Events zuerst; ein Event ist "vorbei", wenn es nur noch 24 Stunden bis zum Löschen hat
        LocalDateTime overFrom = now.plusHours(EventSchedule.HOURS_UNTIL_REMOVAL);
        List<CapoEvent> found = new ArrayList<>(mongoTemplate.find(
                Query.of(query).addCriteria(Criteria.where("expiresAt").gt(overFrom)).with(dbOrder).limit(candidates),
                CapoEvent.class));
        // gerade beendete (ausgegraute) Events nur, wenn noch Platz ist; abgelaufene nie
        if (found.size() < candidates) {
            found.addAll(mongoTemplate.find(
                    Query.of(query).addCriteria(Criteria.where("expiresAt").gt(now).lte(overFrom)).with(dbOrder).limit(candidates),
                    CapoEvent.class));
        }

        Comparator<CapoEvent> order = recentOnly
                ? Comparator.comparing(CapoEvent::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                // schon beendete (ausgegraute) Events ans Ende, sonst nach dem nächsten Termin
                : Comparator.comparing((CapoEvent event) -> EventSchedule.isOver(event, now))
                        .thenComparing((CapoEvent event) -> EventSchedule.nextDate(event, now))
                        .thenComparing(CapoEvent::startTime, Comparator.nullsFirst(Comparator.<LocalTime>naturalOrder()));

        return found.stream()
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
