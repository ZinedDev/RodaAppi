package org.example.backend.services;

import org.example.backend.moderation.ProtectedNames;
import org.example.backend.moderation.WordFilter;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/**
 * Regeln für den öffentlichen Nutzernamen (wird bei Events angezeigt):
 * - 3 bis 20 Zeichen,
 * - lateinische Buchstaben (auch ä, ö, ü, ç, ã …), Ziffern, Leerzeichen, Punkt, Bindestrich, Unterstrich,
 * - mindestens ein Buchstabe, Leerzeichen nicht doppelt (am Anfang und Ende werden sie entfernt),
 * - keine Schimpfwörter und keine Namen, die nach offiziellem Konto klingen (Admin, Support, RodaAppi …),
 * - keine Namen bekannter Großmeister und Mestres (siehe ProtectedNames),
 * - keine Capoeira-Titel wie Mestre, Mestra, Contra-Mestre, Grão-Mestre oder Mestrando, weil niemand
 *   prüfen kann, ob jemand den Titel wirklich trägt.
 * Ob ein Name schon vergeben ist, prüft AppUserService über den Vergleichs-Schlüssel (key).
 */
public final class UsernameRules {

    public static final int MIN_LENGTH = 3;
    public static final int MAX_LENGTH = 20;

    public enum Problem { TOO_SHORT, TOO_LONG, INVALID_CHARACTERS, NOT_ALLOWED }

    // als Teil des Namens verboten (ohne Leerzeichen und Satzzeichen verglichen)
    private static final Set<String> RESERVED_PARTS = Set.of("admin", "rodaappi", "moderator", "support");
    // Capoeira-Titel: im Namen nirgends erlaubt ("mestr" deckt Mestre, Mestra, Contramestre, Mestrando ab)
    private static final Set<String> TITLE_PARTS = Set.of("mestr");
    // Abkürzungen der Titel, als eigenes Wort verboten ("Mtre Gato", "CM Gato")
    private static final Set<String> TITLE_ABBREVIATIONS = Set.of("mtre", "mstre", "mst", "cm", "gm", "cmestre");

    // als ganzer Name verboten
    private static final Set<String> RESERVED_NAMES = Set.of(
            "mod", "root", "system", "team", "staff", "official", "offiziell", "help", "hilfe",
            "null", "undefined", "anonymous", "anonym", "deleted", "geloescht", "geloscht");

    private final WordFilter wordFilter;
    private final ProtectedNames protectedNames;

    public UsernameRules(WordFilter wordFilter, ProtectedNames protectedNames) {
        this.wordFilter = wordFilter;
        this.protectedNames = protectedNames;
    }

    /** Der Name so, wie er gespeichert und angezeigt wird: einheitlich kodiert, ohne Leerzeichen am Rand. */
    public static String clean(String name) {
        return name == null ? "" : Normalizer.normalize(name, Normalizer.Form.NFC).strip();
    }

    /**
     * Schlüssel zum Vergleichen, ob ein Name schon vergeben ist: Groß-/Kleinschreibung zählt nicht
     * ("Formiga" = "formiga"), ähnlich aussehende Unicode-Zeichen werden vereinheitlicht.
     */
    public static String key(String name) {
        return Normalizer.normalize(clean(name), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }

    /** null, wenn der Name gültig ist, sonst das Problem. */
    public Problem check(String rawName) {
        String name = clean(rawName);
        int length = name.codePointCount(0, name.length());
        if (length < MIN_LENGTH) {
            return Problem.TOO_SHORT;
        }
        if (length > MAX_LENGTH) {
            return Problem.TOO_LONG;
        }
        if (!hasOnlyAllowedCharacters(name) || name.contains("  ")) {
            return Problem.INVALID_CHARACTERS;
        }
        if (name.codePoints().noneMatch(Character::isLetter)) {
            return Problem.INVALID_CHARACTERS;
        }
        if (isReserved(name) || hasTitle(name) || !wordFilter.isClean(name) || protectedNames.isProtected(name)) {
            return Problem.NOT_ALLOWED;
        }
        return null;
    }

    private static boolean hasOnlyAllowedCharacters(String name) {
        return name.codePoints().allMatch(c ->
                (Character.isLetter(c) && Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN)
                        || (c >= '0' && c <= '9')
                        || c == ' ' || c == '.' || c == '-' || c == '_');
    }

    private static boolean hasTitle(String name) {
        String plain = Normalizer.normalize(key(name), Normalizer.Form.NFKD).replaceAll("\\p{M}+", "");
        String compact = plain.replaceAll("[^a-z0-9]", "");
        if (TITLE_PARTS.stream().anyMatch(compact::contains)) {
            return true;
        }
        for (String word : plain.split("[^a-z0-9]+")) {
            if (TITLE_ABBREVIATIONS.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isReserved(String name) {
        String compact = Normalizer.normalize(key(name), Normalizer.Form.NFKD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^a-z0-9]", "");
        return RESERVED_NAMES.contains(compact) || RESERVED_PARTS.stream().anyMatch(compact::contains);
    }
}
