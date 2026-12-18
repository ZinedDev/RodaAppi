package org.example.backend.controllers;

import jakarta.validation.Valid;
import org.example.backend.dto.CapoEventDto;
import org.example.backend.models.CapoEvent;
import org.example.backend.dto.CapoEventRegDto;
import org.example.backend.security.CurrentUser;
import org.example.backend.dto.EventLimitsDto;
import org.example.backend.services.ActiveLimitExceededException;
import org.example.backend.services.CapoEventService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/capoevent")
public class CapoEventController {

    private final CapoEventService capoEventService;

    public CapoEventController(CapoEventService capoEventService) {
        this.capoEventService = capoEventService;
    }

    // seitenweise, neueste zuerst: ?page=0&size=50 (höchstens 50 pro Seite)
    @GetMapping
    public List<CapoEventDto> getAll(@AuthenticationPrincipal OAuth2User principal,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "" + CapoEventService.MAX_PAGE_SIZE) int size) {
        return capoEventService.toDtos(capoEventService.getPage(page, size), CurrentUser.idOrNull(principal));
    }

    // wie viele laufende Events der eingeloggte Nutzer hat und noch anlegen darf
    @GetMapping("/limits")
    public ResponseEntity<EventLimitsDto> getLimits(@AuthenticationPrincipal OAuth2User principal) {
        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(capoEventService.getLimits(userId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CapoEventDto> getById(@AuthenticationPrincipal OAuth2User principal, @PathVariable String id) {

        CapoEvent foundEvent = capoEventService.getById(id);
        if (foundEvent == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        return ResponseEntity.status(HttpStatus.OK).body(capoEventService.toDto(foundEvent, CurrentUser.idOrNull(principal)));
    }

    @PostMapping()
    public ResponseEntity<CapoEventDto> create(@AuthenticationPrincipal OAuth2User principal, @Valid @RequestBody CapoEventRegDto regDto) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try {
            // Ersteller kommt immer aus dem Login, nie aus dem Formular
            CapoEvent newEvent = capoEventService.createCapoEvent(userId, CurrentUser.displayName(principal), regDto);
            return ResponseEntity.status(HttpStatus.CREATED).body(capoEventService.toDto(newEvent, userId));
        }
        catch (IllegalArgumentException _) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        catch (ActiveLimitExceededException _) {
            // schon 2 laufende Rodas bzw. 1 laufender Workshop
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
    }

    @PutMapping("/{eventId}")
    public ResponseEntity<CapoEventDto> update(@AuthenticationPrincipal OAuth2User principal, @PathVariable String eventId, @Valid @RequestBody CapoEventRegDto regDto) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try {
            CapoEvent updatedEvent = capoEventService.updateCapoEvent(userId, eventId, regDto);
            return ResponseEntity.status(HttpStatus.OK).body(capoEventService.toDto(updatedEvent, userId));
        }
        catch (IllegalArgumentException _) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        catch (ActiveLimitExceededException _) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        catch (NoSuchElementException _) {
            // auch wenn das Event existiert, aber jemand anderem gehört
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
    }

    @DeleteMapping("/{eventId}")
    public ResponseEntity<Void> deleteById(@AuthenticationPrincipal OAuth2User principal, @PathVariable String eventId) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try {
            capoEventService.deleteById(userId, eventId);
        }
        catch (NoSuchElementException _) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
