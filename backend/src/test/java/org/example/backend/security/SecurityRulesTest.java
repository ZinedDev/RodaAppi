package org.example.backend.security;

import org.example.backend.models.BookmarkContainer;
import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.example.backend.repositories.AppUserRepository;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.testsupport.TestUsers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.stream.IntStream;
import java.util.ArrayList;
import java.util.List;

import static org.example.backend.testsupport.TestEvents.inDays;
import static org.example.backend.testsupport.TestEvents.json;
import static org.example.backend.testsupport.TestEvents.rodaJson;
import static org.example.backend.testsupport.TestLogin.asUser;
import org.example.backend.testsupport.TestEvents;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Prüft gezielt die Angriffe aus der Sicherheitsanalyse:
 * fremde Events ändern/löschen, Events unter fremdem Namen anlegen, fremde Favoriten lesen,
 * fehlender CSRF-Schutz und Massen-Serien.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityRulesTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CapoEventRepository capoEventRepo;
    @Autowired
    private AppUserRepository appUserRepo;

    @Autowired
    private BookmarkContainerRepository bookmarkRepo;

    private static final String OWNER = "owner-1";
    private static final String ATTACKER = "attacker-2";

    private final CapoEvent ownersEvent = TestEvents.roda("ev1", OWNER, "Roda Hamburg", inDays(30));

    private static String validEvent() {
        return json("RODA", "Roda Aberta", "", "19:00", null, inDays(40));
    }

    @BeforeEach
    void setUp() {
        appUserRepo.deleteAll();
        TestUsers.withUsername(appUserRepo, OWNER, "Formiga");
        TestUsers.withUsername(appUserRepo, ATTACKER, "Attacker");
        capoEventRepo.deleteAll();
        bookmarkRepo.deleteAll();
        capoEventRepo.save(ownersEvent);
    }

    // --- ohne Login ---

    @Test
    void publicEventData_containsNoLoginId_onlyTheChosenUsername() throws Exception {
        // Liste, Einzel-Event und Suche sind ohne Login abrufbar: sie dürfen nichts über die Person verraten
        mockMvc.perform(get("/api/capoevent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("ev1"))
                .andExpect(jsonPath("$[0].creatorId").doesNotExist())
                .andExpect(jsonPath("$[0].creatorName").value("Formiga"))
                .andExpect(jsonPath("$[0].ownedByMe").value(false));

        mockMvc.perform(get("/api/capoevent/ev1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creatorId").doesNotExist())
                .andExpect(jsonPath("$.creatorName").value("Formiga"));

        mockMvc.perform(post("/api/capoevent/filters/search").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].creatorId").doesNotExist())
                .andExpect(jsonPath("$[0].creatorName").value("Formiga"));
    }

    @Test
    void ownedByMe_isTrueOnlyForTheCreator() throws Exception {
        mockMvc.perform(get("/api/capoevent/ev1").with(asUser(OWNER)))
                .andExpect(jsonPath("$.ownedByMe").value(true));
        mockMvc.perform(get("/api/capoevent/ev1").with(asUser(ATTACKER)))
                .andExpect(jsonPath("$.ownedByMe").value(false));
    }

    @Test
    void update_withoutLogin_isRejected_andEventUnchanged() throws Exception {
        mockMvc.perform(put("/api/capoevent/ev1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(validEvent()))
                .andExpect(status().isUnauthorized());

        assertEquals("Roda Hamburg", capoEventRepo.findById("ev1").orElseThrow().eventTitle());
    }

    @Test
    void delete_withoutLogin_isRejected_andEventStillExists() throws Exception {
        mockMvc.perform(delete("/api/capoevent/ev1").with(csrf()))
                .andExpect(status().isUnauthorized());

        assertTrue(capoEventRepo.existsById("ev1"));
    }

    @Test
    void oldUrlWithUserIdInPath_isNotReachable() throws Exception {
        mockMvc.perform(delete("/api/capoevent/delete/" + OWNER + "/ev1").with(csrf()))
                .andExpect(status().is4xxClientError());

        assertTrue(capoEventRepo.existsById("ev1"));
    }

    @Test
    void unknownApiPath_isDeniedByDefault() throws Exception {
        mockMvc.perform(get("/api/something-new").with(asUser(OWNER)))
                .andExpect(status().isForbidden());
    }

    // --- mit Login, aber fremdes Event ---

    @Test
    void update_byOtherUser_returnsNotFound_andEventUnchanged() throws Exception {
        mockMvc.perform(put("/api/capoevent/ev1").with(asUser(ATTACKER))
                        .contentType(MediaType.APPLICATION_JSON).content(validEvent()))
                .andExpect(status().isNotFound());

        assertEquals("Roda Hamburg", capoEventRepo.findById("ev1").orElseThrow().eventTitle());
    }

    @Test
    void delete_byOtherUser_returnsNotFound_andEventStillExists() throws Exception {
        mockMvc.perform(delete("/api/capoevent/ev1").with(asUser(ATTACKER)))
                .andExpect(status().isNotFound());

        assertTrue(capoEventRepo.existsById("ev1"));
    }

    @Test
    void delete_byOwner_works() throws Exception {
        mockMvc.perform(delete("/api/capoevent/ev1").with(asUser(OWNER)))
                .andExpect(status().isNoContent());

        assertFalse(capoEventRepo.existsById("ev1"));
    }

    // --- Anlegen ---

    @Test
    void create_ignoresUserIdFromBody_andUsesLogin() throws Exception {
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(validEvent()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownedByMe").value(true));

        assertEquals(1, capoEventRepo.findAllByCreatorId(OWNER).stream()
                .filter(event -> event.eventTitle().equals("Roda Aberta")).count());
    }

    @Test
    void create_withoutCsrfToken_isForbidden() throws Exception {
        long before = capoEventRepo.count();

        mockMvc.perform(post("/api/capoevent").with(oauth2Login())
                        .contentType(MediaType.APPLICATION_JSON).content(validEvent()))
                .andExpect(status().isForbidden());

        assertEquals(before, capoEventRepo.count());
    }

    @Test
    void create_withTooManyDates_isRejected() throws Exception {
        LocalDate[] dates = IntStream.rangeClosed(1, 61).mapToObj(TestEvents::inDays).toArray(LocalDate[]::new);

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda Aberta", dates)))
                .andExpect(status().isBadRequest());

        assertEquals(1, capoEventRepo.count());
    }

    @Test
    void create_rodaWithoutStartTime_isRejected() throws Exception {
        String body = json("RODA", "Roda Aberta", "", null, null, inDays(40));

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_withDateInThePast_isRejected() throws Exception {
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda Aberta", inDays(-2), inDays(5))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_seriesWithManyDates_isStoredAsOneEvent() throws Exception {
        LocalDate[] dates = IntStream.rangeClosed(1, 26).mapToObj(week -> inDays(week * 7)).toArray(LocalDate[]::new);

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda Aberta", dates)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dates.length()").value(26));

        assertEquals(1 + 1, capoEventRepo.count());
    }

    @Test
    void create_withNonHttpsThumbnail_isRejected() throws Exception {
        String body = json("RODA", "Roda Aberta", "javascript:alert(1)", "19:00", null, inDays(40));

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_withTooLongTitle_isRejected() throws Exception {
        String body = validEvent().replace("Roda Aberta", "x".repeat(500));

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_isLimitedToAFewEventsPerUserAtTheSameTime() throws Exception {
        // ownersEvent aus setUp ist bereits eine laufende Roda; eine zweite geht, die dritte nicht
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda 2", inDays(50))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(validEvent()))
                .andExpect(status().isConflict());
    }

    // --- Favoriten und Suche ---

    @Test
    void search_withBookmarkedOnlyAndForeignCreatorId_doesNotLeakForeignBookmarks() throws Exception {
        bookmarkRepo.save(new BookmarkContainer(OWNER, new ArrayList<>(List.of("ev1"))));

        mockMvc.perform(post("/api/capoevent/filters/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookmarkedOnly": true, "creatorId": "%s"}
                                """.formatted(OWNER)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        mockMvc.perform(post("/api/capoevent/filters/search").with(asUser(ATTACKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bookmarkedOnly": true, "creatorId": "%s"}
                                """.formatted(OWNER)))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void search_dashboard_showsOnlyOwnEvents() throws Exception {
        mockMvc.perform(post("/api/capoevent/filters/search").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"isDashboardContent": true, "creatorId": "someone-else"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("ev1"));
    }

    @Test
    void notifications_withoutLogin_areRejected() throws Exception {
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/notifications").with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void logout_requiresPost() throws Exception {
        mockMvc.perform(post("/api/auth/logout").with(asUser(OWNER)))
                .andExpect(status().isNoContent());
    }
}
