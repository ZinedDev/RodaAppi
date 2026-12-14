package org.example.backend.security;

import org.springframework.security.oauth2.core.user.OAuth2User;

/**
 * Liest die Nutzerdaten ausschließlich aus dem Login (OAuth2-Principal).
 * Nutzer-IDs aus URL oder Request-Body werden nie für Berechtigungen verwendet.
 *
 * Die ID ist die ID beim Login-Anbieter (Google: "sub", GitHub: "id"). Google-IDs sind rund
 * 21-stellig, GitHub-IDs kurze Zahlen; sie überschneiden sich in der Praxis nicht.
 * Im Live-Betrieb sollte trotzdem nur ein Anbieter (Google) eingerichtet sein.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** ID des eingeloggten Nutzers oder null, wenn niemand eingeloggt ist. */
    public static String idOrNull(OAuth2User principal) {
        if (principal == null) {
            return null;
        }
        String name = principal.getName();
        return (name == null || name.isBlank()) ? null : name;
    }

    /**
     * Öffentlich sichtbarer Anzeigename: bei GitHub der Benutzername (login),
     * bei Google nur der Vorname (given_name), damit nicht der volle Klarname bei Events steht.
     */
    public static String displayName(OAuth2User principal) {
        if (principal == null) {
            return null;
        }
        for (String attribute : new String[]{"login", "given_name", "name"}) {
            Object value = principal.getAttribute(attribute);
            if (value != null && !value.toString().isBlank()) {
                return limit(value.toString().trim());
            }
        }
        return "Capoeirista";
    }

    private static String limit(String name) {
        return name.length() > 60 ? name.substring(0, 60) : name;
    }
}
