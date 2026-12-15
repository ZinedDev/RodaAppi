package org.example.backend.dto;

// Wie viele laufende Events der eingeloggte Nutzer hat und wie viele erlaubt sind
public record EventLimitsDto(int rodas, int maxRodas, int workshops, int maxWorkshops) {
}
