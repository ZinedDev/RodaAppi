package org.example.backend.models;

import org.example.backend.enums.ReportReason;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

// Eine Meldung zu einem Event. id = eventId + ":" + reporterId, damit jede Person ein Event nur einmal melden kann.
@Document(collection = "reports")
public record EventReport(@Id String id, String eventId, String reporterId, ReportReason reason, LocalDateTime createdAt) {
}
