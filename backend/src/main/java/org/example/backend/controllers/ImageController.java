package org.example.backend.controllers;

import org.example.backend.security.CurrentUser;
import org.example.backend.services.EventImageService;
import org.example.backend.services.ImageRejectedException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

// Event-Bilder: hochladen nur mit Login, ansehen darf jeder
@RestController
@RequestMapping("/api/images")
public class ImageController {

    private final EventImageService imageService;

    public ImageController(EventImageService imageService) {
        this.imageService = imageService;
    }

    // image: das Bild für die Detail-Ansicht, small: dasselbe Bild klein für die Kacheln (beide JPEG, vom Browser verkleinert)
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, String>> upload(@AuthenticationPrincipal OAuth2User principal,
                                                      @RequestParam("image") MultipartFile image,
                                                      @RequestParam("small") MultipartFile small) throws IOException {
        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try {
            String url = imageService.store(userId, image.getBytes(), small.getBytes());
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("url", url));
        } catch (ImageRejectedException e) {
            HttpStatus status = switch (e.reason()) {
                case NOT_AN_IMAGE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
                case TOO_LARGE -> HttpStatus.CONTENT_TOO_LARGE;
                case USER_LIMIT -> HttpStatus.TOO_MANY_REQUESTS;
                case STORAGE_FULL -> HttpStatus.INSUFFICIENT_STORAGE;
            };
            return ResponseEntity.status(status).build();
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<byte[]> get(@PathVariable String id, @RequestParam(name = "size", required = false) String size) {
        byte[] bytes = imageService.load(id, "small".equals(size));
        if (bytes == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        // Ein Bild ändert sich nie (neues Bild = neue Adresse); der Browser darf es lange behalten.
        // Immer als JPEG ausliefern, egal was hochgeladen wurde: so kann nichts als Webseite oder Skript laufen.
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePrivate().immutable())
                .body(bytes);
    }
}
