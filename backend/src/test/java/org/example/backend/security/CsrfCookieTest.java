package org.example.backend.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Eigener, frischer Spring-Kontext: der csrf()-Helfer aus spring-security-test ersetzt im geteilten
 * Kontext das Token-Repository und würde das Cookie-Verhalten verfälschen.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class CsrfCookieTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void csrfCookie_isIssuedForTheFrontend() throws Exception {
        var response = mockMvc.perform(get("/api/auth")).andReturn().getResponse();
        assertTrue(response.getHeaders("Set-Cookie").stream().anyMatch(c -> c.startsWith("XSRF-TOKEN=")));
    }
}
