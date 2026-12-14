package org.example.backend.testsupport;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/** Simuliert einen eingeloggten GitHub-Nutzer mit fester ID (wie im echten Login: Name-Attribut "id"). */
public final class TestLogin {

    private TestLogin() {
    }

    public static RequestPostProcessor asUser(String userId) {
        DefaultOAuth2User user = new DefaultOAuth2User(
                List.of(new SimpleGrantedAuthority("OAUTH2_USER")),
                Map.of("id", userId, "login", "tester" + userId),
                "id");
        RequestPostProcessor login = SecurityMockMvcRequestPostProcessors.oauth2Login().oauth2User(user);
        RequestPostProcessor token = csrf();
        return request -> token.postProcessRequest(login.postProcessRequest(request));
    }
}
