package org.example.backend.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CurrentUserTest {

    private static OAuth2User user(Map<String, Object> attributes, String nameAttribute) {
        return new DefaultOAuth2User(List.of(new SimpleGrantedAuthority("OAUTH2_USER")), attributes, nameAttribute);
    }

    @Test
    void idOrNull_returnsNull_whenNotLoggedIn() {
        assertNull(CurrentUser.idOrNull(null));
    }

    @Test
    void idOrNull_returnsProviderId() {
        assertEquals("123", CurrentUser.idOrNull(user(Map.of("id", 123, "login", "chiko"), "id")));
        assertEquals("108204268033311374519", CurrentUser.idOrNull(user(Map.of("sub", "108204268033311374519"), "sub")));
    }
}
