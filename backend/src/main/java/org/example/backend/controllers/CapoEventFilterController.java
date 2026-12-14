package org.example.backend.controllers;

import org.example.backend.dto.CapoEventFilterDto;
import org.example.backend.models.CapoEvent;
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

    CapoEventFilterController(CapoEventFilterService capoEventFilterService) {
        this.capoEventFilterService = capoEventFilterService;
    }

    @PostMapping("/search")
    public ResponseEntity<List<CapoEvent>> filter(@AuthenticationPrincipal OAuth2User principal, @RequestBody CapoEventFilterDto dto) {
        try {
            // "meine Events" und "meine Favoriten" gelten immer für den eingeloggten Nutzer
            return ResponseEntity.ok(capoEventFilterService.filter(dto, CurrentUser.idOrNull(principal)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
    }
}
