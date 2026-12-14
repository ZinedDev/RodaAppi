package org.example.backend.repositories;

import org.example.backend.models.CapoEvent;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface CapoEventRepository extends MongoRepository<CapoEvent, String> {

    List<CapoEvent> findAllByCreatorId(String creatorId);

    // zählt neu angelegte Events eines Nutzers seit einem Zeitpunkt (Tages-Limit)
    long countByCreatorIdAndCreatedAtAfter(String creatorId, LocalDateTime since);

    Optional<CapoEvent> findByIdAndCreatorId(String id, String creatorId);

    // alle Events, die noch nicht abgelaufen sind
    List<CapoEvent> findAllByExpiresAtAfter(LocalDateTime now);

    // abgelaufene Events (zum Löschen)
    List<CapoEvent> findAllByExpiresAtLessThanEqual(LocalDateTime now);

    // Events, in deren Terminliste mindestens ein Termin vor dem Datum liegt (Kandidaten zum Streichen)
    List<CapoEvent> findAllByDatesLessThan(LocalDate date);
}
