package org.example.backend.models;

import lombok.With;
import org.example.backend.enums.NotificationType;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

// Hinweis für einen Nutzer, dass ein von ihm gemerktes Event geändert oder abgesagt wurde
@With
@Document(collection = "notifications")
public record Notification(
        @Id String id,
        String userId,
        NotificationType type,
        String eventId,
        String eventTitle,
        LocalDateTime createdAt,
        boolean read
) {
}
