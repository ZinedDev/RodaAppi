package org.example.backend.controllers;

import org.example.backend.models.BookmarkContainer;
import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.example.backend.repositories.AppUserRepository;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.testsupport.TestUsers;
import org.example.backend.repositories.NotificationRepository;
import org.example.backend.services.EventExpiryService;
import org.example.backend.testsupport.TestEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.example.backend.testsupport.TestEvents.inDays;
import static org.example.backend.testsupport.TestEvents.json;
import static org.example.backend.testsupport.TestEvents.rodaJson;
import static org.example.backend.testsupport.TestLogin.asUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CapoEventControllerTest {

    private static final String OWNER = "owner-1";
    private static final String FAN = "fan-2";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CapoEventRepository capoEventRepo;
    @Autowired
    private AppUserRepository appUserRepo;
    @Autowired
    private BookmarkContainerRepository bookmarkRepo;
    @Autowired
    private NotificationRepository notificationRepo;
    @Autowired
    private EventExpiryService expiryService;

    @BeforeEach
    void setUp() {
        appUserRepo.deleteAll();
        TestUsers.withUsername(appUserRepo, OWNER, "Owner");
        TestUsers.withUsername(appUserRepo, FAN, "Fan");
        capoEventRepo.deleteAll();
        bookmarkRepo.deleteAll();
        notificationRepo.deleteAll();
    }

    private void fanBookmarks(String... eventIds) {
        bookmarkRepo.save(new BookmarkContainer(FAN, new ArrayList<>(List.of(eventIds))));
    }

    // --- Lesen ---

    @Test
    void getAll_showsUpcomingAndJustFinishedEvents_butNotExpiredOnes() throws Exception {
        capoEventRepo.save(TestEvents.roda("upcoming", OWNER, "Upcoming", inDays(3)));
        // Workshop von gestern: vorbei, wird aber erst 24 Stunden später gelöscht
        capoEventRepo.save(TestEvents.workshop("justOver", OWNER, "Just over", inDays(-1), null));
        capoEventRepo.save(TestEvents.roda("expired", OWNER, "Expired", inDays(-4)));

        mockMvc.perform(get("/api/capoevent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.id=='upcoming')].over").value(false))
                .andExpect(jsonPath("$[?(@.id=='justOver')].over").value(true));

        mockMvc.perform(get("/api/capoevent/expired")).andExpect(status().isNotFound());
    }

    @Test
    void getById_ofSeries_showsRemainingDatesAndNextDate() throws Exception {
        capoEventRepo.save(TestEvents.roda("series", OWNER, "Weekly", inDays(-10), inDays(4), inDays(11)));

        mockMvc.perform(get("/api/capoevent/series"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dates.length()").value(2))
                .andExpect(jsonPath("$.nextDate").value(inDays(4).toString()))
                .andExpect(jsonPath("$.startTime").value("19:00:00"))
                .andExpect(jsonPath("$.over").value(false));
    }

    // --- Anlegen ---

    @Test
    void create_withoutLogin_isRejected() throws Exception {
        mockMvc.perform(post("/api/capoevent").contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda", inDays(5))))
                .andExpect(status().is4xxClientError());
        assertEquals(0, capoEventRepo.count());
    }

    @Test
    void create_rodaSeries_returnsOneEventWithAllDates() throws Exception {
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda im Park", inDays(12), inDays(5))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventTitle").value("Roda im Park"))
                .andExpect(jsonPath("$.dates[0]").value(inDays(5).toString()))
                .andExpect(jsonPath("$.dates[1]").value(inDays(12).toString()))
                .andExpect(jsonPath("$.nextDate").value(inDays(5).toString()))
                .andExpect(jsonPath("$.ownedByMe").value(true))
                .andExpect(jsonPath("$.creatorId").doesNotExist());

        assertEquals(1, capoEventRepo.count());
    }

    @Test
    void create_workshopOverSeveralDays_hasEndDateAndStartTime() throws Exception {
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("WORKSHOP", "Batizado", "", "10:00", inDays(9), inDays(7))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.endDate").value(inDays(9).toString()))
                .andExpect(jsonPath("$.startTime").value("10:00:00"));

        // ein Workshop ist nie eine Serie
        mockMvc.perform(post("/api/capoevent").with(asUser(FAN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("WORKSHOP", "Serie", "", "10:00", null, inDays(7), inDays(14))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_isLimitedToTwoRodasAndOneWorkshopAtTheSameTime() throws Exception {
        for (String title : List.of("Roda 1", "Roda 2")) {
            mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                            .contentType(MediaType.APPLICATION_JSON).content(rodaJson(title, inDays(3), inDays(10))))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda 3", inDays(3))))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(json("WORKSHOP", "Workshop 1", "", "10:00", null, inDays(5))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(json("WORKSHOP", "Workshop 2", "", "10:00", null, inDays(6))))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/capoevent/limits").with(asUser(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rodas").value(2))
                .andExpect(jsonPath("$.maxRodas").value(2))
                .andExpect(jsonPath("$.workshops").value(1))
                .andExpect(jsonPath("$.maxWorkshops").value(1));
        mockMvc.perform(get("/api/capoevent/limits")).andExpect(status().isUnauthorized());

        assertEquals(3, capoEventRepo.count());
    }

    @Test
    void create_withoutDates_isRejected() throws Exception {
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER))
                        .contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda")))
                .andExpect(status().isBadRequest());
    }

    // --- Ändern und Löschen, mit Hinweisen an alle, die das Event gemerkt haben ---

    @Test
    void update_changesEventAndDates_andNotifiesBookmarkersOnce() throws Exception {
        capoEventRepo.save(TestEvents.roda("ev1", OWNER, "Old title", inDays(5), inDays(12)));
        fanBookmarks("ev1");

        for (String title : List.of("New title", "Newer title")) {
            mockMvc.perform(put("/api/capoevent/ev1").with(asUser(OWNER))
                            .contentType(MediaType.APPLICATION_JSON).content(rodaJson(title, inDays(12), inDays(19), inDays(26))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value("ev1"))
                    .andExpect(jsonPath("$.dates.length()").value(3));
        }

        CapoEvent stored = capoEventRepo.findById("ev1").orElseThrow();
        assertEquals("Newer title", stored.eventTitle());
        assertEquals(List.of(inDays(12), inDays(19), inDays(26)), stored.dates());
        assertEquals(1, capoEventRepo.count());

        // zwei Änderungen hintereinander ergeben einen ungelesenen Hinweis
        mockMvc.perform(get("/api/notifications").with(asUser(FAN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("EVENT_CHANGED"))
                .andExpect(jsonPath("$[0].eventId").value("ev1"))
                .andExpect(jsonPath("$[0].read").value(false));

        // der Ersteller selbst und Unbeteiligte bekommen nichts
        mockMvc.perform(get("/api/notifications").with(asUser(OWNER))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void delete_removesEventAndBookmarks_andNotifiesBookmarkers() throws Exception {
        capoEventRepo.save(TestEvents.roda("ev1", OWNER, "Roda Hamburg", inDays(5)));
        capoEventRepo.save(TestEvents.roda("ev2", OWNER, "Other", inDays(6)));
        fanBookmarks("ev1", "ev2");

        mockMvc.perform(delete("/api/capoevent/ev1").with(asUser(OWNER))).andExpect(status().isNoContent());

        assertFalse(capoEventRepo.existsById("ev1"));
        assertEquals(List.of("ev2"), bookmarkRepo.findById(FAN).orElseThrow().bookmarkedIds());

        mockMvc.perform(get("/api/notifications").with(asUser(FAN)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("EVENT_DELETED"))
                .andExpect(jsonPath("$[0].eventTitle").value("Roda Hamburg"));
    }

    @Test
    void notifications_canBeMarkedReadAndCleared_onlyForOneself() throws Exception {
        capoEventRepo.save(TestEvents.roda("ev1", OWNER, "Roda Hamburg", inDays(5)));
        fanBookmarks("ev1");
        mockMvc.perform(delete("/api/capoevent/ev1").with(asUser(OWNER))).andExpect(status().isNoContent());

        // jemand anderes kann die Hinweise weder lesen noch löschen
        mockMvc.perform(delete("/api/notifications").with(asUser("stranger"))).andExpect(status().isNoContent());
        assertEquals(1, notificationRepo.count());

        mockMvc.perform(put("/api/notifications/read").with(asUser(FAN))).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/notifications").with(asUser(FAN))).andExpect(jsonPath("$[0].read").value(true));

        mockMvc.perform(delete("/api/notifications").with(asUser(FAN))).andExpect(status().isNoContent());
        assertEquals(0, notificationRepo.count());
    }

    // --- Aufräumen ---

    @Test
    void cleanUp_deletesExpiredEventsSilently_andTrimsPastDatesOfSeries() {
        capoEventRepo.save(TestEvents.roda("expired", OWNER, "Expired", inDays(-4)));
        capoEventRepo.save(TestEvents.workshop("justOver", OWNER, "Just over", inDays(-1), null));
        capoEventRepo.save(TestEvents.roda("series", OWNER, "Weekly", inDays(-10), inDays(-3), inDays(4)));
        capoEventRepo.save(TestEvents.workshop("workshop", OWNER, "Workshop", inDays(-6), inDays(1)));
        fanBookmarks("expired", "series");

        expiryService.cleanUp();

        assertFalse(capoEventRepo.existsById("expired"));
        assertTrue(capoEventRepo.existsById("justOver"));
        assertEquals(List.<LocalDate>of(inDays(4)), capoEventRepo.findById("series").orElseThrow().dates());
        // mehrtägiger Workshop läuft noch: sein Termin bleibt, obwohl der erste Tag lange her ist
        assertEquals(List.<LocalDate>of(inDays(-6)), capoEventRepo.findById("workshop").orElseThrow().dates());

        assertEquals(List.of("series"), bookmarkRepo.findById(FAN).orElseThrow().bookmarkedIds());
        assertEquals(0, notificationRepo.count());
    }

    @Test
    void getAll_isPaged_withAtMost50PerPage() throws Exception {
        for (int i = 0; i < 60; i++) {
            capoEventRepo.save(TestEvents.roda("e" + i, OWNER, "Roda " + i, inDays(3)));
        }

        mockMvc.perform(get("/api/capoevent")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(50));
        mockMvc.perform(get("/api/capoevent").param("size", "1000")).andExpect(jsonPath("$.length()").value(50));
        mockMvc.perform(get("/api/capoevent").param("page", "1")).andExpect(jsonPath("$.length()").value(10));
        mockMvc.perform(get("/api/capoevent").param("page", "2").param("size", "25")).andExpect(jsonPath("$.length()").value(10));
    }

    @Test
    void cleanUp_deletesManyExpiredEventsInPortions() {
        List<CapoEvent> expired = new ArrayList<>();
        for (int i = 0; i < 450; i++) {
            expired.add(TestEvents.roda("old" + i, OWNER, "Old " + i, inDays(-5)));
        }
        capoEventRepo.saveAll(expired);
        capoEventRepo.save(TestEvents.roda("keep", OWNER, "Keep", inDays(3)));
        fanBookmarks("old1", "keep");

        expiryService.cleanUp();

        assertEquals(1, capoEventRepo.count());
        assertEquals(List.of("keep"), bookmarkRepo.findById(FAN).orElseThrow().bookmarkedIds());
    }

    @Test
    void create_needsAChosenUsername_andEventsShowOnlyThatName() throws Exception {
        mockMvc.perform(post("/api/capoevent").with(asUser("nameless")).contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda", inDays(5))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.reason").value("USERNAME_REQUIRED"));

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER)).contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda", inDays(5))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.creatorName").value("Owner"));
    }

    @Test
    void createAndUpdate_rejectOffensiveTexts_withFieldAndRule() throws Exception {
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER)).contentType(MediaType.APPLICATION_JSON).content(rodaJson("Roda für Arschlöcher", inDays(5))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.reason").value("CONTENT_REJECTED"))
                .andExpect(jsonPath("$.field").value("eventTitle"))
                .andExpect(jsonPath("$.rule").value("WORDS"));

        capoEventRepo.save(TestEvents.roda("mine", OWNER, "Roda", inDays(3)));
        mockMvc.perform(put("/api/capoevent/mine").with(asUser(OWNER)).contentType(MediaType.APPLICATION_JSON).content(rodaJson("Visit www.casino-win.com", inDays(3))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.rule").value("WORDS"));
        assertEquals("Roda", capoEventRepo.findById("mine").orElseThrow().eventTitle());
    }
}
