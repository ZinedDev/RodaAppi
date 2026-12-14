package org.example.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.With;
import org.example.backend.data.LocationData;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.enums.RepetitionRhythmEnumType;

import java.time.LocalDateTime;

// userId und userName werden vom Server aus dem Login gesetzt; Werte aus dem Request werden überschrieben
@With
public record CapoEventRegDto(
        String userId,
        String userName,
        @NotBlank @Size(max = 120) String eventTitle,
        @Size(max = 5000) String eventDescription,
        // optional; wenn gesetzt, nur ein https-Link ohne Leer- und Sonderzeichen, die CSS oder HTML aufbrechen könnten
        @Size(max = 2048) @Pattern(regexp = "^$|^https://[^\\s\"'()<>\\\\]+$") String thumbnail,
        @NotNull @Valid LocationData locationData,
        @NotNull LocalDateTime eventStart,
        @NotNull LocalDateTime eventEnd,
        @NotNull CapoEventEnumType eventType,
        @NotNull RepetitionRhythmEnumType repRhythm,
        LocalDateTime repUntil) {
}
