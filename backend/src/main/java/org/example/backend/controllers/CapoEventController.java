package org.example.backend.controllers;

import jakarta.validation.Valid;
import org.example.backend.dto.CapoEventDto;
import org.example.backend.models.CapoEvent;
import org.example.backend.dto.CapoEventRegDto;
import org.example.backend.security.CurrentUser;
import org.example.backend.dto.EventLimitsDto;
import org.example.backend.services.ActiveLimitExceededException;
import org.example.backend.moderation.ContentRejectedException;
import org.example.backend.services.AppUserService;
import org.example.backend.services.CapoEventService;
import org.example.backend.services.ReportService;
import org.example.backend.dto.ReportDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/capoevent")
public class CapoEventController {

    private final CapoEventService capoEventService;
    private final AppUserService appUserService;
    private final ReportService reportService;

    public CapoEventController(CapoEventService capoEventService, AppUserService appUserService, ReportService reportService) {
        this.capoEventService = capoEventService;
        this.appUserService = appUserService;
        this.reportService = reportService;
    }

    // ein Text verstößt gegen die Regeln (Schimpfwörter, Spam): 422 mit Feld und Regel, damit das Formular es anzeigen kann
    private ResponseEntity<Object> contentRejected(ContentRejectedException e) {
        return ResponseEntity.unprocessableContent().body(Map.of(
                "reason", "CONTENT_REJECTED", "field", e.field(), "rule", e.rule().name()));
    }

    // Events anlegen und ändern geht erst, wenn die Person einen eigenen Nutzernamen gewählt hat
    private ResponseEntity<Object> usernameRequired() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("reason", "USERNAME_REQUIRED"));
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

        CapoEvent foundEvent = capoEventService.getById(id, CurrentUser.idOrNull(principal));
        if (foundEvent == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        return ResponseEntity.status(HttpStatus.OK).body(capoEventService.toDto(foundEvent, CurrentUser.idOrNull(principal)));
    }

    @PostMapping()
    public ResponseEntity<Object> create(@AuthenticationPrincipal OAuth2User principal, @Valid @RequestBody CapoEventRegDto regDto) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!appUserService.hasUsername(userId)) {
            return usernameRequired();
        }

        try {
            // Ersteller kommt immer aus dem Login, nie aus dem Formular
            CapoEvent newEvent = capoEventService.createCapoEvent(userId, regDto);
            return ResponseEntity.status(HttpStatus.CREATED).body(capoEventService.toDto(newEvent, userId));
        }
        catch (IllegalArgumentException _) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        catch (ActiveLimitExceededException _) {
            // schon 2 laufende Rodas bzw. 1 laufender Workshop
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        catch (ContentRejectedException e) {
            return contentRejected(e);
        }
    }

    @PutMapping("/{eventId}")
    public ResponseEntity<Object> update(@AuthenticationPrincipal OAuth2User principal, @PathVariable String eventId, @Valid @RequestBody CapoEventRegDto regDto) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!appUserService.hasUsername(userId)) {
            return usernameRequired();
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
        catch (ContentRejectedException e) {
            return contentRejected(e);
        }
        catch (NoSuchElementException _) {
            // auch wenn das Event existiert, aber jemand anderem gehört
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
    }

    /**
     * Ein fremdes Event melden (Melden-Knopf), Body: {"reason": "OFFENSIVE_TEXT" | "OFFENSIVE_PICTURE" | "SPAM" | "NOT_CAPOEIRA" | "OTHER"}.
     * 204: gemeldet (oder schon früher gemeldet), 400: eigenes Event oder kein Grund, 404: gibt es nicht, 429: zu viele Meldungen heute.
     */
    @PostMapping("/{eventId}/report")
    public ResponseEntity<Void> report(@AuthenticationPrincipal OAuth2User principal, @PathVariable String eventId, @RequestBody ReportDto dto) {
        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            reportService.report(userId, eventId, dto == null ? null : dto.reason());
            return ResponseEntity.noContent().build();
        } catch (NoSuchElementException _) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        } catch (IllegalArgumentException _) {
            return ResponseEntity.badRequest().build();
        } catch (ReportService.TooManyReportsException _) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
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
