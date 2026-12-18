package org.example.backend.moderation;

import org.example.backend.data.LocationData;
import org.example.backend.dto.CapoEventRegDto;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.moderation.ContentRejectedException.Rule;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ContentCheckerTest {

    private final ContentChecker checker = new ContentChecker(WordFilter.fromResources());

    private static CapoEventRegDto event(String title, String description, String specifics) {
        LocationData place = new LocationData("Germany", "Hamburg", "Hamburg", "Hauptstraße", "1", specifics);
        return new CapoEventRegDto(title, description, "", place, CapoEventEnumType.RODA, List.of(LocalDate.of(2027, 1, 20)), LocalTime.of(19, 0), null);
    }

    private ContentRejectedException rejected(CapoEventRegDto event) {
        return assertThrows(ContentRejectedException.class, () -> checker.check(event));
    }

    @Test
    void normalEvent_withContactAndTwoLinksInDescription_isFine() {
        assertDoesNotThrow(() -> checker.check(event("RODA ABERTA HAMBURG",
                "Offene Roda für alle Gruppen. Anmeldung: https://example.org/anmeldung, Infos auf www.capoeira-hamburg.de. "
                        + "Fragen an info@capoeira-hamburg.de oder 040 1234567.",
                "Hinterhof, 2. Etage")));
    }

    @Test
    void offensiveWords_areRejected_inEveryTextField() {
        assertEquals("eventTitle", rejected(event("Scheiß Roda", "", "")).field());
        assertEquals("eventDescription", rejected(event("Roda", "nur für Hurensöhne", "")).field());
        assertEquals("specifics", rejected(event("Roda", "", "neben dem Casino")).field());
    }

    @Test
    void contactDetailsInTitle_areRejected() {
        assertEquals(Rule.CONTACT_IN_TITLE, rejected(event("Roda www.my-shop.com", "", "")).rule());
        assertEquals(Rule.CONTACT_IN_TITLE, rejected(event("Roda mail me ana@example.org", "", "")).rule());
        assertEquals(Rule.CONTACT_IN_TITLE, rejected(event("Roda +49 170 1234567", "", "")).rule());
    }

    @Test
    void tooManyLinks_shouting_andRepeatedCharacters_areRejected() {
        assertEquals(Rule.LINKS, rejected(event("Roda", "a.com b.com c.com", "")).rule());
        assertEquals(Rule.LINKS, rejected(event("Roda", "", "see https://maps.example.org")).rule());
        assertEquals(Rule.SHOUTING, rejected(event("Roda", "KOMMT ALLE ZUR BESTEN RODA DER GANZEN STADT HEUTE", "")).rule());
        assertEquals(Rule.REPEATED_CHARACTERS, rejected(event("Roda!!!!!!!!!!", "", "")).rule());
    }
}
