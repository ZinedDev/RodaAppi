package org.example.backend.repositories;

import org.example.backend.models.CapoEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface CapoEventRepository extends MongoRepository<CapoEvent, String> {

    List<CapoEvent> findAllByCreatorId(String creatorId);

    Optional<CapoEvent> findByIdAndCreatorId(String id, String creatorId);

    // Events, die noch nicht abgelaufen sind, seitenweise
    List<CapoEvent> findAllByExpiresAtAfterAndHiddenAtIsNull(LocalDateTime now, Pageable page);
}
