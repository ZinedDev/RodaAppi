package org.example.backend.controllers;

import org.example.backend.models.BookmarkContainer;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.enums.RepetitionRhythmEnumType;
import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.example.backend.repositories.CapoEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.example.backend.testsupport.TestLogin.asUser;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class BookmarkControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookmarkContainerRepository bookmarkContainerRepository;

    @Autowired
    private CapoEventRepository capoEventRepository;

    @BeforeEach
    void cleanDB(){
        bookmarkContainerRepository.deleteAll();
        capoEventRepository.deleteAll();
        // Favoriten sind nur für existierende Events erlaubt
        capoEventRepository.save(new CapoEvent("e1", "2", "s1", 0, "other", "Roda", "", "", null,
                LocalDateTime.of(2027, 1, 1, 19, 0), LocalDateTime.of(2027, 1, 1, 21, 0),
                CapoEventEnumType.RODA, RepetitionRhythmEnumType.ONCE, LocalDateTime.now()));
    }

    @Test
    @WithMockUser
    void getBookmarksFromUser_shouldReturnOk_andEmptyList_whenUserHasNoBookmarkDoc() throws Exception {

        mockMvc.perform(get("/api/bookmarks")
                        .with(asUser("1")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    @WithMockUser
    void getBookmarksFromUser_shouldReturnOk_andList_whenUserHasBookmarks() throws Exception {
        bookmarkContainerRepository.save(new BookmarkContainer("1", List.of("e1", "e2")));

        mockMvc.perform(get("/api/bookmarks")
                        .with(asUser("1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("e1"))
                .andExpect(jsonPath("$[1]").value("e2"));
    }

    @Test
    @WithMockUser
    void updateBookmark_shouldReturnOk_true_andPersistBookmark_whenNew() throws Exception {

        mockMvc.perform(put("/api/bookmarks/e1")
                        .with(asUser("1")))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));

        mockMvc.perform(get("/api/bookmarks")
                        .with(asUser("1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("e1"));
    }

    @Test
    @WithMockUser
    void updateBookmark_shouldReturnConflict_whenAlreadyBookmarked() throws Exception {
        bookmarkContainerRepository.save(new BookmarkContainer("1", new java.util.ArrayList<>(List.of("e1"))));

        mockMvc.perform(put("/api/bookmarks/e1")
                        .with(asUser("1")))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser
    void deleteBookmark_shouldReturnOk_true_andDeleteContainer_whenLastBookmarkRemoved() throws Exception {

        bookmarkContainerRepository.save(new BookmarkContainer("1", new java.util.ArrayList<>(List.of("e1"))));

        mockMvc.perform(delete("/api/bookmarks/e1")
                        .with(asUser("1")))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));

        mockMvc.perform(get("/api/bookmarks")
                        .with(asUser("1")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    @WithMockUser
    void deleteBookmark_shouldReturnOk_true_whenRemovingNonExistingId_butKeepsOtherBookmarks() throws Exception {

        bookmarkContainerRepository.save(new BookmarkContainer("1", new java.util.ArrayList<>(List.of("e1", "e2"))));

        mockMvc.perform(delete("/api/bookmarks/e999")
                        .with(asUser("1")))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));

        mockMvc.perform(get("/api/bookmarks")
                        .with(asUser("1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("e1"))
                .andExpect(jsonPath("$[1]").value("e2"));
    }

    @Test
    @WithMockUser
    void deleteBookmark_shouldReturnServerError_whenUserHasNoBookmarkDoc() throws Exception {
        mockMvc.perform(delete("/api/bookmarks/e1")
                        .with(asUser("1")))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateBookmark_shouldReturnNotFound_whenEventDoesNotExist() throws Exception {
        mockMvc.perform(put("/api/bookmarks/does-not-exist")
                        .with(asUser("1")))
                .andExpect(status().isNotFound());
    }

    @Test
    void bookmarks_areSeparatedPerUser() throws Exception {
        bookmarkContainerRepository.save(new BookmarkContainer("1", new java.util.ArrayList<>(List.of("e1"))));

        // Nutzer 2 sieht nur seine eigenen (leeren) Favoriten
        mockMvc.perform(get("/api/bookmarks")
                        .with(asUser("2")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void bookmarks_requireLogin() throws Exception {
        mockMvc.perform(get("/api/bookmarks"))
                .andExpect(status().isUnauthorized());
    }
}
