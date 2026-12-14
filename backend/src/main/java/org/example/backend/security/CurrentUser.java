package org.example.backend.security;

import org.springframework.security.oauth2.core.user.OAuth2User;

/**
 * Liest die Nutzerdaten ausschließlich aus dem Login (OAuth2-Principal).
 * Nutzer-IDs aus URL oder Request-Body werden nie für Berechtigungen verwendet.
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

    /** Anzeigename des eingeloggten Nutzers (GitHub: login, Google: name). */
    public static String displayName(OAuth2User principal) {
        if (principal == null) {
            return null;
        }
        Object login = principal.getAttribute("login");
        if (login != null) {
            return login.toString();
        }
        Object name = principal.getAttribute("name");
        return name != null ? name.toString() : principal.getName();
    }
}
