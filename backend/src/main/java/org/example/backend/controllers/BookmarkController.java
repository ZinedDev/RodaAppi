package org.example.backend.controllers;

import org.example.backend.security.CurrentUser;
import org.example.backend.services.BookmarkService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;


import java.util.List;
import java.util.NoSuchElementException;

// Favoriten gehören immer dem eingeloggten Nutzer; eine Nutzer-ID in der URL gibt es nicht
@RestController
@RequestMapping("/api/bookmarks")
public class BookmarkController {

    private final BookmarkService bookmarkService;

    public BookmarkController(BookmarkService bookmarkService) {
        this.bookmarkService = bookmarkService;
    }

    @GetMapping
    public ResponseEntity<List<String>> getBookmarksFromUser(@AuthenticationPrincipal OAuth2User principal) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        List<String> bookmarks = bookmarkService.getAllBookmarkedEventsFromUser(userId);
        return ResponseEntity.status(HttpStatus.OK).body(bookmarks);
    }

    @PutMapping("/{eventId}")
    public ResponseEntity<Boolean> updateBookmark(@AuthenticationPrincipal OAuth2User principal, @PathVariable String eventId) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try{
            boolean bAdded = bookmarkService.addEventIdToBookmarks(userId, eventId);
            return ResponseEntity.status(HttpStatus.OK).body(bAdded);
        }
        catch(IllegalArgumentException _) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(null);
        }
        catch(NoSuchElementException _) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
        }
        catch(MatchException _){
            return ResponseEntity.status(HttpStatus.CONFLICT).body(null);
        }
    }

    @DeleteMapping("/{eventId}")
    public ResponseEntity<Boolean> deleteBookmark(@AuthenticationPrincipal OAuth2User principal, @PathVariable String eventId) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try{
           boolean bRemoved =  bookmarkService.removeEventIdFromBookmark(userId, eventId);
           return ResponseEntity.status(HttpStatus.OK).body(bRemoved);
        }
        catch(IllegalArgumentException _){
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(null);
        }
        catch (NoSuchElementException _) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(null);
        }
    }
}
