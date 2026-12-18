package org.example.backend.moderation;

import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Findet Schimpfwörter, Beleidigungen und typische Spam-Wörter in einem Text.
 * Die Listen stehen in src/main/resources/moderation/ und lassen sich dort ohne Programmieren ergänzen.
 *
 * Vor dem Vergleich wird der Text vereinheitlicht, damit einfache Tricks nicht helfen:
 * Groß-/Kleinschreibung, Akzente (ã → a, ß → ss), Ziffern statt Buchstaben (f1ck, 5ex),
 * Buchstaben mit Leerzeichen oder Punkten dazwischen (a r s c h) und gedehnte Wörter (fuuuck).
 */
public final class WordFilter {

    private static final String WHOLE_WORDS_FILE = "moderation/nur-ganze-woerter.txt";
    private static final String WORD_PARTS_FILE = "moderation/auch-in-wortteilen.txt";

    // gedehnte Wörter nur bei längeren Listenwörtern vergleichen ("xxx" würde sonst zu "x")
    private static final int MIN_LENGTH_FOR_STRETCHED = 4;

    private final Set<String> wholeWords = new HashSet<>();
    private final Set<String> wholeWordsStretched = new HashSet<>();
    private final List<String> phrases = new ArrayList<>();
    private final List<String> wordParts = new ArrayList<>();

    public WordFilter(List<String> wholeWordList, List<String> wordPartList) {
        for (String entry : wholeWordList) {
            String word = String.join(" ", tokens(entry));
            if (word.isEmpty()) {
                continue;
            }
            if (word.contains(" ")) {
                phrases.add(word);
                continue;
            }
            wholeWords.add(word);
            String stretched = collapseRepeats(word);
            if (stretched.length() >= MIN_LENGTH_FOR_STRETCHED) {
                wholeWordsStretched.add(stretched);
            }
        }
        for (String entry : wordPartList) {
            String word = String.join("", tokens(entry));
            if (!word.isEmpty()) {
                wordParts.add(collapseRepeats(word));
            }
        }
    }

    /** Liest die beiden Listen aus src/main/resources/moderation/. */
    public static WordFilter fromResources() {
        return new WordFilter(readList(WHOLE_WORDS_FILE), readList(WORD_PARTS_FILE));
    }

    private static List<String> readList(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read word list " + path, e);
        }
    }

    /** Das erste gefundene Listenwort, oder leer, wenn der Text in Ordnung ist. */
    public Optional<String> findBlocked(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        List<String> tokens = withJoinedSingleLetters(tokens(text));

        for (String token : tokens) {
            // gedehnte Schreibweise (shiiit) nur prüfen, wenn das Wort wirklich gedehnt ist,
            // sonst würde z. B. "pora" wie "porra" behandelt
            if (wholeWords.contains(token) || (isStretched(token) && wholeWordsStretched.contains(collapseRepeats(token)))) {
                return Optional.of(token);
            }
            String stretched = collapseRepeats(token);
            for (String part : wordParts) {
                if (stretched.contains(part)) {
                    return Optional.of(part);
                }
            }
        }

        String joined = " " + String.join(" ", tokens) + " ";
        for (String phrase : phrases) {
            if (joined.contains(" " + phrase + " ")) {
                return Optional.of(phrase);
            }
        }
        return Optional.empty();
    }

    public boolean isClean(String text) {
        return findBlocked(text).isEmpty();
    }

    /** Vereinheitlichte Wörter eines Textes: klein, ohne Akzente, Ziffern-Tricks aufgelöst, nur Buchstaben. */
    static List<String> tokens(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace("ß", "ss");
        String withoutAccents = Normalizer.normalize(lower, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "");

        List<String> result = new ArrayList<>();
        for (String raw : withoutAccents.split("[^\\p{L}\\p{N}@$!]+")) {
            if (raw.isEmpty() || raw.chars().noneMatch(Character::isLetter)) {
                // reine Zahlen und Satzzeichen sind keine Wörter
                continue;
            }
            String word = replaceLookalikes(raw).replaceAll("[^\\p{L}]", "");
            if (!word.isEmpty()) {
                result.add(word);
            }
        }
        return result;
    }

    // f1ck → fick, 5ex → sex, @rsch → arsch, sh!t → shit
    private static String replaceLookalikes(String word) {
        StringBuilder out = new StringBuilder(word.length());
        for (char c : word.toCharArray()) {
            out.append(switch (c) {
                case '0' -> 'o';
                case '1', '!' -> 'i';
                case '3' -> 'e';
                case '4', '@' -> 'a';
                case '5', '$' -> 's';
                case '7' -> 't';
                default -> c;
            });
        }
        return out.toString();
    }

    // "a r s c h" → zusätzlich "arsch" prüfen
    private static List<String> withJoinedSingleLetters(List<String> tokens) {
        List<String> result = new ArrayList<>(tokens);
        StringBuilder run = new StringBuilder();
        for (String token : tokens) {
            if (token.length() == 1) {
                run.append(token);
                continue;
            }
            if (run.length() >= 3) {
                result.add(run.toString());
            }
            run.setLength(0);
        }
        if (run.length() >= 3) {
            result.add(run.toString());
        }
        return result;
    }

    // mindestens drei gleiche Buchstaben hintereinander
    private static boolean isStretched(String word) {
        for (int i = 2; i < word.length(); i++) {
            if (word.charAt(i) == word.charAt(i - 1) && word.charAt(i) == word.charAt(i - 2)) {
                return true;
            }
        }
        return false;
    }

    // fuuuuck → fuck, scheisse → scheise (Listenwörter werden genauso behandelt)
    static String collapseRepeats(String word) {
        StringBuilder out = new StringBuilder(word.length());
        for (int i = 0; i < word.length(); i++) {
            if (i == 0 || word.charAt(i) != word.charAt(i - 1)) {
                out.append(word.charAt(i));
            }
        }
        return out.toString();
    }
}
