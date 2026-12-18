package org.example.backend.security;

import org.example.backend.models.AppUser;
import org.example.backend.repositories.AppUserRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.example.backend.testsupport.TestLogin;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import org.springframework.util.Assert;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

@SpringBootTest()
@AutoConfigureMockMvc
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository appUserRepository;

    @BeforeEach
    void cleanDb() {appUserRepository.deleteAll();}

    AppUser testUser1 = AppUser.builder().id("1").username("chiko").usernameKey("chiko").createdIds(List.of("2")).bookmarkedIds(List.of("3")).build();

    private final String appUserJSON = """
            {
            "id":"1",
            "username": "chiko"
            }
            """;

    @Test
    void getMe() throws Exception{

        appUserRepository.save(testUser1);

        mockMvc.perform(MockMvcRequestBuilders.get("/api/auth")
                        .with(oidcLogin().idToken(token -> token
                                .subject(testUser1.id()))))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().json(appUserJSON));
    }

    @Test
    void getMe_respondsWithBadRequest_whenUserIsnull() throws Exception{

        MvcResult result= mockMvc.perform(MockMvcRequestBuilders.get("/api/auth"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andReturn();

        Assertions.assertNotNull(result);

    }

    @Test
    void getMe_respondsWithNotFound_whenUserWithGivenIdIsNotInRepo() throws Exception{

        appUserRepository.save(testUser1);

        MvcResult result= mockMvc.perform(MockMvcRequestBuilders.get("/api/auth")
                        .with(oidcLogin().userInfoToken(token -> token
                                .claim("id", "2"))))
                .andExpect(MockMvcResultMatchers.status().isNotFound())
                .andReturn();

        Assertions.assertNotNull(result);
    }

    @Test
    void getLoginProviders_listsOnlyConfiguredProviders() throws Exception {

        mockMvc.perform(MockMvcRequestBuilders.get("/api/auth/providers"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().json("""
                        [{"id": "github", "name": "GitHub"}]
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void health_isPublic() throws Exception {

        mockMvc.perform(MockMvcRequestBuilders.get("/api/health"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value("ok"));
    }

    @Test
    void setUsername_savesTheChosenName_andRejectsInvalidOrTakenNames() throws Exception {
        appUserRepository.save(testUser1);

        mockMvc.perform(MockMvcRequestBuilders.put("/api/auth/username")
                        .with(TestLogin.asUser("new-user"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\": \"  Formiga Preta \"}"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath("$.username").value("Formiga Preta"));

        mockMvc.perform(MockMvcRequestBuilders.get("/api/auth").with(TestLogin.asUser("new-user")))
                .andExpect(MockMvcResultMatchers.jsonPath("$.username").value("Formiga Preta"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.usernameChangeAllowedFrom").isNotEmpty());

        // vergeben, egal wie geschrieben
        mockMvc.perform(MockMvcRequestBuilders.put("/api/auth/username")
                        .with(TestLogin.asUser("someone"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\": \"CHIKO\"}"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andExpect(MockMvcResultMatchers.jsonPath("$.reason").value("TAKEN"));

        mockMvc.perform(MockMvcRequestBuilders.put("/api/auth/username")
                        .with(TestLogin.asUser("someone"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\": \"Mestre Pequeno\"}"))
                .andExpect(MockMvcResultMatchers.status().isBadRequest())
                .andExpect(MockMvcResultMatchers.jsonPath("$.reason").value("NOT_ALLOWED"));

        // ohne Login gar nicht
        mockMvc.perform(MockMvcRequestBuilders.put("/api/auth/username").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"username\": \"Formiga\"}"))
                .andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }
}
