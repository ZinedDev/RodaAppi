package org.example.backend.controllers;

import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.models.BookmarkContainer;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.testsupport.TestEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.List;

import static org.example.backend.testsupport.TestEvents.inDays;
import static org.example.backend.testsupport.TestLogin.asUser;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CapoEventFilterControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CapoEventRepository capoEventRepo;
    @Autowired
    private BookmarkContainerRepository bookmarkRepo;

    @BeforeEach
    void setUp() {
        capoEventRepo.deleteAll();
        bookmarkRepo.deleteAll();

        capoEventRepo.save(TestEvents.roda("soon", "u1", "Soon", inDays(2)));
        capoEventRepo.save(TestEvents.roda("series", "u1", "Weekly", inDays(-10), inDays(5), inDays(12), inDays(40)));
        capoEventRepo.save(TestEvents.workshop("workshop", "u2", "Workshop", inDays(20), inDays(22)));
        capoEventRepo.save(TestEvents.roda("lisbon", "u2", "Lisboa", inDays(8)).withLocationData(TestEvents.LISBON));
        // Workshop von gestern: vorbei, wird aber erst 24 Stunden später gelöscht
        capoEventRepo.save(TestEvents.workshop("justOver", "u2", "Just over", inDays(-1), null));
        capoEventRepo.save(TestEvents.roda("expired", "u2", "Expired", inDays(-5)));
    }

    private ResultActions search(String json) throws Exception {
        return mockMvc.perform(post("/api/capoevent/filters/search").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk());
    }

    private static String day(int days) {
        return "\"" + inDays(days) + "T00:00:00\"";
    }

    @Test
    void defaultSearch_sortsByNextDate_keepsJustFinishedGreyedOutAtTheEnd_andHidesExpired() throws Exception {
        search("{\"upcomingDays\": 365}")
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].id").value("soon"))
                .andExpect(jsonPath("$[0].over").value(false))
                .andExpect(jsonPath("$[1].id").value("series"))
                .andExpect(jsonPath("$[1].nextDate").value(inDays(5).toString()))
                .andExpect(jsonPath("$[2].id").value("lisbon"))
                .andExpect(jsonPath("$[3].id").value("workshop"))
                // schon beendet: steht ausgegraut am Ende
                .andExpect(jsonPath("$[4].id").value("justOver"))
                .andExpect(jsonPath("$[4].over").value(true));
    }

    @Test
    void search_withoutAnyFilter_stillHidesExpiredEvents() throws Exception {
        search("{}").andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    void search_byDateRange_findsSeriesByAnyOfItsDates() throws Exception {
        search("{\"startsAfter\": " + day(10) + ", \"startsBefore\": " + day(14) + "}")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("series"));
    }

    @Test
    void search_byDateRange_findsWorkshopThatIsRunningInThatRange() throws Exception {
        // der Workshop beginnt an Tag 20 und geht bis Tag 22
        search("{\"startsAfter\": " + day(21) + ", \"startsBefore\": " + day(30) + "}")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("workshop"));
    }

    @Test
    void search_byPlaceAndType() throws Exception {
        search("{\"country\": \"Portugal\"}")
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("lisbon"));

        search("{\"eventType\": \"" + CapoEventEnumType.WORKSHOP + "\"}")
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value("workshop"))
                .andExpect(jsonPath("$[1].id").value("justOver"));
    }

    @Test
    void search_withEndBeforeStart_isRejected() throws Exception {
        mockMvc.perform(post("/api/capoevent/filters/search").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startsAfter\": " + day(10) + ", \"startsBefore\": " + day(5) + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void search_dashboardAndBookmarks_areOnlyForTheLoggedInUser() throws Exception {
        bookmarkRepo.save(new BookmarkContainer("u1", new ArrayList<>(List.of("lisbon", "expired"))));

        search("{\"isDashboardContent\": true}").andExpect(jsonPath("$.length()").value(0));
        search("{\"bookmarkedOnly\": true}").andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(post("/api/capoevent/filters/search").with(asUser("u1"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"isDashboardContent\": true}"))
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(post("/api/capoevent/filters/search").with(asUser("u1"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"bookmarkedOnly\": true}"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value("lisbon"));
    }

    @Test
    void search_respectsLimit() throws Exception {
        for (int i = 0; i < 12; i++) {
            capoEventRepo.save(TestEvents.roda("more" + i, "u3", "More " + i, inDays(60 + i)));
        }
        search("{\"limit\": 10}").andExpect(jsonPath("$.length()").value(10));
    }

    @Test
    void search_manyJustFinishedEvents_doNotPushOutUpcomingOnes() throws Exception {
        for (int i = 0; i < 40; i++) {
            capoEventRepo.save(TestEvents.workshop("over" + i, "u3", "Over " + i, inDays(-1), null));
        }
        capoEventRepo.save(TestEvents.roda("later", "u3", "Later", inDays(60)));

        search("{\"limit\": 10}")
                .andExpect(jsonPath("$.length()").value(10))
                .andExpect(jsonPath("$[0].id").value("soon"))
                .andExpect(jsonPath("$[?(@.id=='later')]").exists());
    }

    @Test
    void search_tooLargeRequest_isRejected() throws Exception {
        String huge = "{\"city\": \"" + "x".repeat(70 * 1024) + "\"}";
        mockMvc.perform(post("/api/capoevent/filters/search").contentType(MediaType.APPLICATION_JSON).content(huge))
                .andExpect(status().isContentTooLarge());
    }
}
