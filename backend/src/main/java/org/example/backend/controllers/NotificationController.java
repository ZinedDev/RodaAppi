package org.example.backend.controllers;

import org.example.backend.models.Notification;
import org.example.backend.security.CurrentUser;
import org.example.backend.services.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Hinweise gehören immer dem eingeloggten Nutzer; eine Nutzer-ID in der URL gibt es nicht
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<List<Notification>> getOwn(@AuthenticationPrincipal OAuth2User principal) {
        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(notificationService.getForUser(userId));
    }

    @PutMapping("/read")
    public ResponseEntity<Void> markAllRead(@AuthenticationPrincipal OAuth2User principal) {
        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        notificationService.markAllRead(userId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> deleteAll(@AuthenticationPrincipal OAuth2User principal) {
        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        notificationService.deleteAllForUser(userId);
        return ResponseEntity.noContent().build();
    }
}
