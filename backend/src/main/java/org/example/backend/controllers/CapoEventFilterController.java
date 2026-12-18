package org.example.backend.controllers;

import org.example.backend.dto.CapoEventFilterDto;
import org.example.backend.dto.CapoEventDto;
import org.example.backend.services.CapoEventService;
import org.example.backend.security.CurrentUser;
import org.example.backend.services.CapoEventFilterService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/capoevent/filters")
public class CapoEventFilterController {

    CapoEventFilterService capoEventFilterService;

    CapoEventService capoEventService;

    CapoEventFilterController(CapoEventFilterService capoEventFilterService, CapoEventService capoEventService) {
        this.capoEventFilterService = capoEventFilterService;
        this.capoEventService = capoEventService;
    }

    @PostMapping("/search")
    public ResponseEntity<List<CapoEventDto>> filter(@AuthenticationPrincipal OAuth2User principal, @RequestBody CapoEventFilterDto dto) {
        try {
            // "meine Events" und "meine Favoriten" gelten immer für den eingeloggten Nutzer
            String userId = CurrentUser.idOrNull(principal);
            return ResponseEntity.ok(capoEventService.toDtos(capoEventFilterService.filter(dto, userId), userId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
    }
}
