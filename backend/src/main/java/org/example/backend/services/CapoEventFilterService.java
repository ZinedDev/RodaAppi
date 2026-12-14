package org.example.backend.services;
import org.example.backend.dto.CapoEventFilterDto;
import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

@Service
public class CapoEventFilterService {

    private final BookmarkContainerRepository bookmarkRepository;
    private final MongoTemplate mongoTemplate;

    public CapoEventFilterService(MongoTemplate mongoTemplate,  BookmarkContainerRepository bookmarkRepository) {
        this.mongoTemplate = mongoTemplate;
        this.bookmarkRepository = bookmarkRepository;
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
                    .map(org.example.backend.models.BookmarkContainer::bookmarkedIds)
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

        LocalDateTime startsAfter = dto.startsAfter();
        LocalDateTime startsBefore = dto.startsBefore();

        Integer upcomingDays = dto.upcomingDays();
        if (upcomingDays != null && upcomingDays > 0) {

            LocalDateTime now = LocalDateTime.now();
            now = now.withHour(0).withMinute(0).withSecond(0).withNano(0);
            LocalDateTime until = now.plusDays(upcomingDays + 1 );

            if (startsAfter == null || now.isAfter(startsAfter)) {
                startsAfter = now;
            }

            if (startsBefore == null || until.isBefore(startsBefore)) {
                startsBefore = until;
            }
        }

        if (startsAfter != null && startsBefore != null && startsBefore.isBefore(startsAfter)) {
            throw new IllegalArgumentException("startsBefore cannot be before startsAfter");
        }

        boolean hasStartBound = false;
        Criteria startCriteria = Criteria.where("eventStart");

        if (startsAfter != null) {
            startsAfter = startsAfter.withHour(0).withMinute(0).withSecond(0).withNano(0);
            startCriteria = startCriteria.gte(startsAfter);
            hasStartBound = true;
        }

        if (startsBefore != null) {
            startsBefore = startsBefore.withHour(23).withMinute(59).withSecond(59).withNano(0);
            startCriteria = startCriteria.lte(startsBefore);
            hasStartBound = true;
        }

        if (hasStartBound) {
            query.addCriteria(startCriteria);
        }

        if (Boolean.TRUE.equals(dto.recentOnly())) {
            query.with(Sort.by(Sort.Direction.DESC, "createdAt"));
        } else {
            query.with(Sort.by(Sort.Direction.ASC, "eventStart"));
        }

        int limit = dto.limit() == null ? 20 : dto.limit();
        if (limit != 10 && limit != 20 && limit != 30) {
            limit = 20;
        }
        query.limit(limit);

        return mongoTemplate.find(query, CapoEvent.class);
    }
}