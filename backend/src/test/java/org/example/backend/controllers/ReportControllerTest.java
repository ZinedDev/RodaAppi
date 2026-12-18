package org.example.backend.controllers;

import org.example.backend.enums.NotificationType;
import org.example.backend.repositories.AppUserRepository;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.repositories.EventReportRepository;
import org.example.backend.repositories.NotificationRepository;
import org.example.backend.testsupport.TestEvents;
import org.example.backend.testsupport.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.example.backend.testsupport.TestEvents.inDays;
import static org.example.backend.testsupport.TestEvents.rodaJson;
import static org.example.backend.testsupport.TestLogin.asUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ReportControllerTest {

    private static final String OWNER = "owner-1";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CapoEventRepository capoEventRepo;
    @Autowired
    private EventReportRepository reportRepo;
    @Autowired
    private NotificationRepository notificationRepo;
    @Autowired
    private AppUserRepository appUserRepo;

    @BeforeEach
    void setUp() {
        capoEventRepo.deleteAll();
        reportRepo.deleteAll();
        notificationRepo.deleteAll();
        appUserRepo.deleteAll();
        TestUsers.withUsername(appUserRepo, OWNER, "Owner");
        capoEventRepo.save(TestEvents.roda("ev1", OWNER, "Roda", inDays(3)));
    }

    private ResultActions report(String userId, String reason) throws Exception {
        return mockMvc.perform(post("/api/capoevent/ev1/report").with(asUser(userId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"" + reason + "\"}"));
    }

    @Test
    void report_needsLogin_andCannotBeUsedOnOwnEvent() throws Exception {
        mockMvc.perform(post("/api/capoevent/ev1/report").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"SPAM\"}"))
                .andExpect(status().isUnauthorized());
        report(OWNER, "SPAM").andExpect(status().isBadRequest());
        report("u1", "NONSENSE").andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/capoevent/nope/report").with(asUser("u1")).contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"SPAM\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void afterThreeDifferentPeopleReport_theEventIsHidden_exceptForItsCreator() throws Exception {
        report("u1", "OFFENSIVE_PICTURE").andExpect(status().isNoContent());
        // dieselbe Person zählt nur einmal
        report("u1", "OFFENSIVE_PICTURE").andExpect(status().isNoContent());
        report("u2", "SPAM").andExpect(status().isNoContent());
        assertNull(capoEventRepo.findById("ev1").orElseThrow().hiddenAt());

        report("u3", "OFFENSIVE_TEXT").andExpect(status().isNoContent());
        assertNotNull(capoEventRepo.findById("ev1").orElseThrow().hiddenAt());

        mockMvc.perform(get("/api/capoevent")).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/capoevent/ev1").with(asUser("u1"))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/capoevent/filters/search").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(jsonPath("$.length()").value(0));

        // die Person, die es angelegt hat, sieht es weiter (mit Hinweis) und wird benachrichtigt
        mockMvc.perform(get("/api/capoevent/ev1").with(asUser(OWNER))).andExpect(jsonPath("$.hidden").value(true));
        mockMvc.perform(post("/api/capoevent/filters/search").with(asUser(OWNER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isDashboardContent\": true}"))
                .andExpect(jsonPath("$.length()").value(1));
        assertEquals(NotificationType.EVENT_HIDDEN, notificationRepo.findAll().getFirst().type());

        // überarbeitet: wieder sichtbar, alte Meldungen verfallen
        mockMvc.perform(put("/api/capoevent/ev1").with(asUser(OWNER)).contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda neu", inDays(3))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hidden").value(false));
        assertEquals(0, reportRepo.count());
        mockMvc.perform(get("/api/capoevent")).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void reportsPerPersonAndDay_areLimited() throws Exception {
        for (int i = 0; i < 20; i++) {
            capoEventRepo.save(TestEvents.roda("other" + i, "someone", "Roda " + i, inDays(3)));
            mockMvc.perform(post("/api/capoevent/other" + i + "/report").with(asUser("u1"))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"reason\": \"SPAM\"}"))
                    .andExpect(status().isNoContent());
        }
        report("u1", "SPAM").andExpect(status().isTooManyRequests());
    }
}
