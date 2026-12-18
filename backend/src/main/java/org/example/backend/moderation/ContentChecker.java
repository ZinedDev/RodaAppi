package org.example.backend.moderation;

import org.example.backend.dto.CapoEventRegDto;
import org.example.backend.moderation.ContentRejectedException.Rule;
import org.springframework.stereotype.Service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prüft die Texte eines Events, bevor es gespeichert wird, damit nichts Anstößiges erscheint und
 * RodaAppi nicht für fremde Zwecke (Werbung, Spam) benutzt wird:
 * - keine Wörter aus den Listen in src/main/resources/moderation/ (Schimpfwörter, Beleidigungen, Spam-Wörter),
 * - im Titel keine Links, E-Mail-Adressen oder Telefonnummern,
 * - in der Beschreibung höchstens 2 Links (z. B. Anmeldung und Gruppen-Seite),
 * - in Straße und Orts-Hinweis keine Links,
 * - kein Text, der fast nur aus Großbuchstaben besteht, und keine langen Zeichen-Wiederholungen (!!!!!!!!!!).
 * Bilder werden hier nicht geprüft.
 */
@Service
public class ContentChecker {

    static final int MAX_LINKS_IN_DESCRIPTION = 2;
    static final int MIN_LETTERS_FOR_SHOUTING = 30;
    static final double MAX_UPPERCASE_SHARE = 0.8;
    static final int MAX_REPEATED_CHARACTERS = 10;

    private static final Pattern LINK = Pattern.compile(
            "(?i)(https?://|www\\.)\\S+|\\b[\\w-]+\\.(com|net|org|de|br|pt|eu|io|ly|me|info|biz|xyz|ru|top|shop|app|link|gl|co|tv|club|online|site)\\b(/\\S*)?");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]+");
    private static final Pattern PHONE = Pattern.compile("(\\+|\\b0)[\\d ()/-]{7,}\\d");
    private static final Pattern REPEATED = Pattern.compile("(.)\\1{" + (MAX_REPEATED_CHARACTERS - 1) + ",}");

    private final WordFilter wordFilter;

    public ContentChecker(WordFilter wordFilter) {
        this.wordFilter = wordFilter;
    }

    /** Wirft ContentRejectedException, wenn ein Text nicht in Ordnung ist. */
    public void check(CapoEventRegDto event) {
        String title = event.eventTitle();
        checkCommon("eventTitle", title);
        if (title != null && (LINK.matcher(title).find() || EMAIL.matcher(title).find() || PHONE.matcher(title).find())) {
            throw new ContentRejectedException("eventTitle", Rule.CONTACT_IN_TITLE);
        }

        String description = event.eventDescription();
        checkCommon("eventDescription", description);
        if (countLinks(description) > MAX_LINKS_IN_DESCRIPTION) {
            throw new ContentRejectedException("eventDescription", Rule.LINKS);
        }

        if (event.locationData() != null) {
            checkPlaceText("street", event.locationData().street());
            checkPlaceText("streetNumber", event.locationData().streetNumber());
            checkPlaceText("specifics", event.locationData().specifics());
        }
    }

    private void checkPlaceText(String field, String text) {
        checkCommon(field, text);
        if (countLinks(text) > 0) {
            throw new ContentRejectedException(field, Rule.LINKS);
        }
    }

    private void checkCommon(String field, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        if (!wordFilter.isClean(text)) {
            throw new ContentRejectedException(field, Rule.WORDS);
        }
        if (REPEATED.matcher(text).find()) {
            throw new ContentRejectedException(field, Rule.REPEATED_CHARACTERS);
        }
        if (isShouting(text)) {
            throw new ContentRejectedException(field, Rule.SHOUTING);
        }
    }

    private static int countLinks(String text) {
        if (text == null) {
            return 0;
        }
        // E-Mail-Adressen sind keine Links (ihre Domain würde sonst mitgezählt)
        Matcher matcher = LINK.matcher(EMAIL.matcher(text).replaceAll(" "));
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    // längerer Text fast nur in Großbuchstaben (kurze Titel wie "RODA BERLIN" sind erlaubt)
    private static boolean isShouting(String text) {
        long letters = text.codePoints().filter(Character::isLetter).count();
        if (letters < MIN_LETTERS_FOR_SHOUTING) {
            return false;
        }
        long upper = text.codePoints().filter(Character::isUpperCase).count();
        return (double) upper / letters > MAX_UPPERCASE_SHARE;
    }
}
