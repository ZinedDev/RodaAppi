package org.example.backend.security;

import org.example.backend.data.LocationData;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.enums.RepetitionRhythmEnumType;
import org.example.backend.models.BookmarkContainer;
import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.example.backend.repositories.CapoEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.example.backend.testsupport.TestLogin.asUser;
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
    private BookmarkContainerRepository bookmarkRepo;

    private static final String OWNER = "owner-1";
    private static final String ATTACKER = "attacker-2";

    private final CapoEvent ownersEvent = new CapoEvent("ev1", OWNER, "series1", 0, "owner", "Roda Hamburg", "desc",
            "", new LocationData("Germany", "Hamburg", "Hamburg", "Street", "1", ""),
            LocalDateTime.of(2027, 3, 1, 19, 0), LocalDateTime.of(2027, 3, 1, 21, 0),
            CapoEventEnumType.RODA, RepetitionRhythmEnumType.ONCE, LocalDateTime.now());

    private static String eventJson(String start, String end, String rhythm, String repUntil, String thumbnail) {
        return """
                {
                  "userId": "someone-else",
                  "userName": "fake name",
                  "eventTitle": "Roda Aberta",
                  "eventDescription": "Bring water",
                  "thumbnail": "%s",
                  "locationData": {"country": "Germany", "state": "Hamburg", "city": "Hamburg", "street": "Street", "streetNumber": "1"},
                  "eventStart": "%s",
                  "eventEnd": "%s",
                  "eventType": "RODA",
                  "repRhythm": "%s",
                  "repUntil": %s
                }
                """.formatted(thumbnail, start, end, rhythm, repUntil == null ? "null" : "\"" + repUntil + "\"");
    }

    private static String validEvent() {
        return eventJson("2027-03-01T19:00:00", "2027-03-01T21:00:00", "ONCE", null, "https://example.com/pic.jpg");
    }

    @BeforeEach
    void setUp() {
        capoEventRepo.deleteAll();
        bookmarkRepo.deleteAll();
        capoEventRepo.save(ownersEvent);
    }

    // --- ohne Login ---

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
                .andExpect(jsonPath("$.creatorId").value(OWNER))
                .andExpect(jsonPath("$.creatorName").value("tester" + OWNER));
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
    void create_hugeDailySeries_isRejected() throws Exception {
        String body = eventJson("2027-03-01T19:00:00", "2027-03-01T21:00:00", "DAILY", "2999-01-01T00:00:00", "");

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        assertEquals(1, capoEventRepo.count());
    }

    @Test
    void create_seriesWithoutRepUntil_isRejected() throws Exception {
        String body = eventJson("2027-03-01T19:00:00", "2027-03-01T21:00:00", "WEEKLY", null, "");

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_weeklySeriesForHalfAYear_isAccepted() throws Exception {
        String body = eventJson("2027-03-01T19:00:00", "2027-03-01T21:00:00", "WEEKLY", "2027-09-01T00:00:00", "");

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());

        assertEquals(1 + 27, capoEventRepo.count());
    }

    @Test
    void create_withNonHttpsThumbnail_isRejected() throws Exception {
        String body = eventJson("2027-03-01T19:00:00", "2027-03-01T21:00:00", "ONCE", null, "javascript:alert(1)");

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
    void create_isLimitedPerUserPerDay() throws Exception {
        // ownersEvent aus setUp zählt bereits als 1 neues Event von heute
        for (int i = 0; i < 19; i++) {
            String body = eventJson("2027-04-%02dT19:00:00".formatted(i + 1), "2027-04-%02dT21:00:00".formatted(i + 1), "ONCE", null, "");
            mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(validEvent()))
                .andExpect(status().isTooManyRequests());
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
    void logout_requiresPost() throws Exception {
        mockMvc.perform(post("/api/auth/logout").with(asUser(OWNER)))
                .andExpect(status().isNoContent());
    }
}
