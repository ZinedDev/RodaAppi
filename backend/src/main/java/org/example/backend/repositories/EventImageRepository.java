package org.example.backend.repositories;

import org.example.backend.models.EventImage;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface EventImageRepository extends MongoRepository<EventImage, String> {

    long countByOwnerId(String ownerId);

    boolean existsByIdAndOwnerId(String id, String ownerId);
}
