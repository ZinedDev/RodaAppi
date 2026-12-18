package org.example.backend.moderation;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WordFilterTest {

    private final WordFilter filter = WordFilter.fromResources();

    @ParameterizedTest
    @ValueSource(strings = {
            "Du Arschloch", "so ein A r s c h", "f1ck dich", "FUUUUCK", "Scheiße", "drecksfotze",
            "vai tomar no cu, porra", "seu viado", "puta que pariu", "Hurensohn!!", "sh!t happens",
            "Free casino bonus", "Buy viagra now", "Join my OnlyFans", "sieg heil", "Heil Hitler"})
    void offensiveAndSpamTexts_areFound(String text) {
        assertTrue(filter.findBlocked(text).isPresent(), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Roda im Marsch-Park", "Cocktails nach der Roda", "Macaco, Queixada und Rabo de Arraia",
            "Negativa und Bananeira üben", "Treffpunkt: Hauptbahnhof, 19:00", "3 x pro Woche",
            "Ansporn für alle Anfänger", "Workshop mit Mestre Gato", "Roda 2027 in Lisboa",
            "Bitte Wasser mitbringen", "Essen und Trinken: Pastelaria Pora"})
    void normalCapoeiraTexts_areFine(String text) {
        assertFalse(filter.findBlocked(text).isPresent(), text);
    }
}
