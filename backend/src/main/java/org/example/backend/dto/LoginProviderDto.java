package org.example.backend.dto;

/** Ein eingerichteter Login-Anbieter, z. B. id "google", name "Google". */
public record LoginProviderDto(String id, String name) {
}
