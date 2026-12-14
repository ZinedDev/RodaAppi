package org.example.backend.data;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.With;

@With
public record LocationData(
        @NotBlank @Size(max = 100) String country,
        @Size(max = 100) String state,
        @NotBlank @Size(max = 100) String city,
        @Size(max = 150) String street,
        @Size(max = 20) String streetNumber,
        @Size(max = 300) String specifics) {
}
