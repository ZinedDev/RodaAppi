package org.example.backend.repositories;

import org.example.backend.models.EventReport;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;

@Repository
public interface EventReportRepository extends MongoRepository<EventReport, String> {

    long countByEventId(String eventId);

    long countByReporterIdAndCreatedAtAfter(String reporterId, LocalDateTime after);

    void deleteAllByEventIdIn(Collection<String> eventIds);
}
