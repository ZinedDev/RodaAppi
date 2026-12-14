package org.example.backend.repositories;

import org.example.backend.enums.NotificationType;
import org.example.backend.models.Notification;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface NotificationRepository extends MongoRepository<Notification, String> {

    List<Notification> findTop50ByUserIdOrderByCreatedAtDesc(String userId);

    List<Notification> findAllByUserIdAndReadFalse(String userId);

    boolean existsByUserIdAndEventIdAndTypeAndReadFalse(String userId, String eventId, NotificationType type);

    void deleteAllByUserId(String userId);

    void deleteAllByCreatedAtBefore(LocalDateTime cutoff);
}
