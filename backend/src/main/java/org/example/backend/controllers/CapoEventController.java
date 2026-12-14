package org.example.backend.controllers;

import jakarta.validation.Valid;
import org.example.backend.dto.CapoEventRegDto;
import org.example.backend.dto.PartOfSeriesDto;
import org.example.backend.enums.EditScope;
import org.example.backend.models.CapoEvent;
import org.example.backend.security.CurrentUser;
import org.example.backend.services.CapoEventService;
import org.example.backend.services.CreationLimitExceededException;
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

    @GetMapping
    public List<CapoEvent> getAll() {
        return capoEventService.getAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<CapoEvent> getById(@PathVariable String id) {

        CapoEvent foundEvent = capoEventService.getById(id);
        if (foundEvent == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        return ResponseEntity.status(HttpStatus.OK).body(foundEvent);
    }

    @PostMapping()
    public ResponseEntity<CapoEvent> create(@AuthenticationPrincipal OAuth2User principal, @Valid @RequestBody CapoEventRegDto regDto) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try{
            // Ersteller kommt immer aus dem Login, nie aus dem Formular
            CapoEventRegDto ownedDto = regDto
                    .withUserId(userId)
                    .withUserName(CurrentUser.displayName(principal));
            CapoEvent newEvent = capoEventService.createCapoEvent(ownedDto);
            return ResponseEntity.status(HttpStatus.CREATED).body(newEvent);
        }
        catch (IllegalArgumentException _){
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        catch (CreationLimitExceededException _){
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        catch(MatchException _){
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
    }

    @PutMapping("/{eventId}")
    public ResponseEntity<CapoEvent> update(@AuthenticationPrincipal OAuth2User principal, @PathVariable String eventId, @Valid @RequestBody CapoEventRegDto regDto, @RequestParam (defaultValue = "ONLY_THIS") EditScope editScope) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try{
            CapoEvent updatedEvent = capoEventService.updateCapoEvent(userId, eventId, regDto, editScope);
            return ResponseEntity.status(HttpStatus.OK).body(updatedEvent);
        }
        catch (IllegalArgumentException _){
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        catch(NoSuchElementException _){
            // auch wenn das Event existiert, aber jemand anderem gehört
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        catch(MatchException _){
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
    }

    @GetMapping("/{eventId}/{seriesId}/{occurrenceIndex}")
    public ResponseEntity<PartOfSeriesDto> getPartOfSeries(@PathVariable String eventId, @PathVariable String seriesId, @PathVariable int occurrenceIndex) {

        try{
            PartOfSeriesDto dto = capoEventService.getPartOfSeriesDto(eventId,seriesId,occurrenceIndex);
            return ResponseEntity.status(HttpStatus.OK).body(dto);
        }
        catch (IllegalArgumentException _){
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }

    @DeleteMapping("/{eventId}")
    public ResponseEntity<Void> deleteById(@AuthenticationPrincipal OAuth2User principal, @PathVariable String eventId, @RequestParam (defaultValue = "ONLY_THIS") EditScope editScope) {

        String userId = CurrentUser.idOrNull(principal);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try {
            capoEventService.deleteById(userId, eventId, editScope) ;
        }
        catch (NoSuchElementException _) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        catch(IllegalArgumentException _){
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }

        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
