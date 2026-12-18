package org.example.backend.moderation;

import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Namen bekannter Großmeister und Mestres, die niemand als Nutzernamen nehmen darf, damit sich keiner
 * als jemand Bekanntes ausgibt. Die Listen stehen in src/main/resources/moderation/mestres-*.txt.
 * Verglichen wird ohne Groß-/Kleinschreibung, Akzente, Leerzeichen und Satzzeichen
 * ("Mestre João-Pequeno" = "mestrejoaopequeno").
 */
public final class ProtectedNames {

    private static final String ALWAYS_FILE = "moderation/mestres-immer-gesperrt.txt";
    private static final String WITH_TITLE_FILE = "moderation/mestres-mit-titel-gesperrt.txt";

    // Titel, die vor einem Namen stehen können (längere zuerst, damit "graomestre" vor "mestre" greift)
    private static final List<String> TITLES = List.of(
            "graomestre", "grandmestre", "grandmaster", "contramestre", "contramestra", "contra",
            "mestranda", "mestrando", "mestre", "mestra", "master", "mtre", "mest", "gm", "cm");

    private final Set<String> always;
    private final Set<String> withTitle;

    public ProtectedNames(List<String> alwaysList, List<String> withTitleList) {
        this.always = alwaysList.stream().map(ProtectedNames::compact).filter(s -> !s.isEmpty()).collect(Collectors.toSet());
        this.withTitle = withTitleList.stream().map(ProtectedNames::compact).filter(s -> !s.isEmpty()).collect(Collectors.toSet());
    }

    public static ProtectedNames fromResources() {
        return new ProtectedNames(readList(ALWAYS_FILE), readList(WITH_TITLE_FILE));
    }

    private static List<String> readList(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read name list " + path, e);
        }
    }

    /** true, wenn der Name einen geschützten Mestre-Namen benutzt. */
    public boolean isProtected(String name) {
        String compact = compact(name);
        if (compact.isEmpty()) {
            return false;
        }
        for (String protectedName : always) {
            if (compact.contains(protectedName)) {
                return true;
            }
        }
        for (String title : TITLES) {
            if (compact.startsWith(title)) {
                String rest = compact.substring(title.length());
                if (withTitle.contains(rest) || always.contains(rest)) {
                    return true;
                }
            }
        }
        return false;
    }

    static String compact(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace("ß", "ss");
        return Normalizer.normalize(lower, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^a-z0-9]", "");
    }
}
