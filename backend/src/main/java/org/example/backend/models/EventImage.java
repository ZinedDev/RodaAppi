package org.example.backend.models;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

// Ein hochgeladenes Event-Bild in zwei Größen: groß für die Detail-Ansicht, klein für die Kacheln.
// Das Verkleinern passiert schon im Browser; hier kommen nur kleine JPEG-Dateien an.
@Document(collection = "images")
public record EventImage(
        @Id String id,
        String ownerId,
        byte[] data,
        byte[] smallData,
        LocalDateTime createdAt
) {
}
