package org.example.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.With;
import org.example.backend.data.LocationData;
import org.example.backend.enums.CapoEventEnumType;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// Was das Formular schickt. Wer das Event anlegt, steht hier absichtlich nicht drin:
// Der Ersteller kommt immer aus dem Login.
@With
public record CapoEventRegDto(
        @NotBlank @Size(max = 120) String eventTitle,
        @Size(max = 5000) String eventDescription,
        // optional; wenn gesetzt, die Adresse eines vorher hochgeladenen Bildes (/api/images/...). Fremde Links gibt es nicht.
        @Pattern(regexp = "^$|" + "^/api/images/[0-9a-f]{32}$") String thumbnail,
        @NotNull @Valid LocationData locationData,
        @NotNull CapoEventEnumType eventType,
        // ein Termin = Einzel-Event, mehrere = Serie (nur Rodas)
        @NotEmpty @Size(max = 60) List<@NotNull LocalDate> dates,
        // Pflicht; beim Workshop gilt sie für den ersten Tag
        LocalTime startTime,
        // nur bei Workshops: letzter Tag, wenn er über mehrere Tage geht
        LocalDate endDate) {
}
