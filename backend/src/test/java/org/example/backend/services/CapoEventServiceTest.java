package org.example.backend.services;

import org.example.backend.dto.CapoEventRegDto;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.enums.NotificationType;
import org.example.backend.models.CapoEvent;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.testsupport.TestEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CapoEventServiceTest {

    // "jetzt" ist für diese Tests fest: Sonntag, 10. Januar 2027, 12 Uhr
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 10);
    private final Clock clock = Clock.fixed(Instant.parse("2027-01-10T12:00:00Z"), ZoneOffset.UTC);

    private final CapoEventRepository repo = Mockito.mock(CapoEventRepository.class);
    private final BookmarkCleanupService bookmarkCleanup = Mockito.mock(BookmarkCleanupService.class);
    private final NotificationService notifications = Mockito.mock(NotificationService.class);
    private final CapoEventService service = new CapoEventService(repo, bookmarkCleanup, notifications, clock);

    private static CapoEventRegDto roda(LocalTime time, LocalDate... dates) {
        return new CapoEventRegDto("Roda", "desc", "", TestEvents.HAMBURG, CapoEventEnumType.RODA, List.of(dates), time, null);
    }

    private static CapoEventRegDto workshop(LocalDate endDate, LocalDate... dates) {
        return new CapoEventRegDto("Workshop", "desc", "", TestEvents.HAMBURG, CapoEventEnumType.WORKSHOP, List.of(dates), LocalTime.of(10, 0), endDate);
    }

    private CapoEvent existing(LocalDate... dates) {
        List<LocalDate> list = List.of(dates);
        LocalTime time = LocalTime.of(19, 0);
        return new CapoEvent("ev1", "owner", "Owner", "Old title", "", "", TestEvents.HAMBURG, CapoEventEnumType.RODA, list, time, null,
                EventSchedule.expiresAt(CapoEventEnumType.RODA, list, time, null), LocalDateTime.of(2027, 1, 1, 8, 0));
    }

    @BeforeEach
    void setUp() {
        when(repo.save(any(CapoEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void create_series_isOneEventWithSortedDistinctDates_andCreatorFromLogin() {
        CapoEvent created = service.createCapoEvent("owner", "Owner",
                roda(LocalTime.of(19, 0), TODAY.plusDays(14), TODAY.plusDays(7), TODAY.plusDays(14)));

        assertEquals(List.of(TODAY.plusDays(7), TODAY.plusDays(14)), created.dates());
        assertEquals("owner", created.creatorId());
        assertEquals("Owner", created.creatorName());
        assertEquals(LocalTime.of(19, 0), created.startTime());
        // letzter Termin 19 Uhr + 6 Stunden (vorbei) + 24 Stunden
        assertEquals(TODAY.plusDays(14).atTime(19, 0).plusHours(30), created.expiresAt());
        verify(repo).save(any(CapoEvent.class));
    }

    @Test
    void create_roda_needsStartTime_andHasNoEndDate() {
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", "Owner", roda(null, TODAY.plusDays(1))));

        CapoEventRegDto withEnd = roda(LocalTime.of(19, 0), TODAY.plusDays(1)).withEndDate(TODAY.plusDays(3));
        assertNull(service.createCapoEvent("owner", "Owner", withEnd).endDate());
    }

    @Test
    void create_workshop_hasNoTime_andOptionalEndDate() {
        CapoEvent created = service.createCapoEvent("owner", "Owner", workshop(TODAY.plusDays(3), TODAY.plusDays(1)));

        assertNull(created.startTime());
        assertEquals(TODAY.plusDays(3), created.endDate());
        assertEquals(TODAY.plusDays(5).atStartOfDay(), created.expiresAt());
    }

    @Test
    void create_workshop_rejectsInvalidEndDates() {
        LocalDate start = TODAY.plusDays(5);
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", "Owner", workshop(start.minusDays(1), start)));
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", "Owner", workshop(start.plusDays(32), start)));
        // Enddatum nur beim Einzel-Termin
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", "Owner", workshop(start.plusDays(1), start, start.plusDays(7))));
    }

    @Test
    void create_rejectsPastDates_farFutureDates_andTooManyDates() {
        LocalTime time = LocalTime.of(19, 0);
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", "Owner", roda(time, TODAY.minusDays(1))));
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", "Owner", roda(time, TODAY.plusDays(CapoEventService.MAX_DAYS_IN_FUTURE + 1))));

        LocalDate[] tooMany = IntStream.rangeClosed(1, CapoEventService.MAX_DATES_PER_EVENT + 1).mapToObj(TODAY::plusDays).toArray(LocalDate[]::new);
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", "Owner", roda(time, tooMany)));

        verify(repo, never()).save(any(CapoEvent.class));
    }

    @Test
    void create_isLimitedPerDay() {
        when(repo.countByCreatorIdAndCreatedAtAfter(any(), any())).thenReturn((long) CapoEventService.MAX_NEW_EVENTS_PER_USER_PER_DAY);

        assertThrows(CreationLimitExceededException.class,
                () -> service.createCapoEvent("owner", "Owner", roda(LocalTime.of(19, 0), TODAY.plusDays(1))));
    }

    @Test
    void update_changesDatesOfTheSameEvent_andNotifiesBookmarkers() {
        when(repo.findByIdAndCreatorId("ev1", "owner")).thenReturn(Optional.of(existing(TODAY.plusDays(1), TODAY.plusDays(8))));

        CapoEvent updated = service.updateCapoEvent("owner", "ev1", roda(LocalTime.of(20, 0), TODAY.plusDays(8), TODAY.plusDays(15)));

        assertEquals("ev1", updated.id());
        assertEquals(List.of(TODAY.plusDays(8), TODAY.plusDays(15)), updated.dates());
        assertEquals(LocalTime.of(20, 0), updated.startTime());
        assertEquals("Roda", updated.eventTitle());
        verify(notifications).notifyBookmarkers(updated, NotificationType.EVENT_CHANGED);
    }

    @Test
    void update_keepsAlreadyPlannedPastDate_butRejectsNewPastDate() {
        // gestern war ein Termin der Serie; er steht noch in der Liste
        when(repo.findByIdAndCreatorId("ev1", "owner")).thenReturn(Optional.of(existing(TODAY.minusDays(1), TODAY.plusDays(6))));

        CapoEvent updated = service.updateCapoEvent("owner", "ev1", roda(LocalTime.of(19, 0), TODAY.minusDays(1), TODAY.plusDays(6)));
        assertEquals(2, updated.dates().size());

        assertThrows(IllegalArgumentException.class,
                () -> service.updateCapoEvent("owner", "ev1", roda(LocalTime.of(19, 0), TODAY.minusDays(3), TODAY.plusDays(6))));
    }

    @Test
    void update_ofForeignOrMissingEvent_throwsNotFound_andNotifiesNobody() {
        when(repo.findByIdAndCreatorId("ev1", "attacker")).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class,
                () -> service.updateCapoEvent("attacker", "ev1", roda(LocalTime.of(19, 0), TODAY.plusDays(1))));
        verify(repo, never()).save(any(CapoEvent.class));
        verify(notifications, never()).notifyBookmarkers(any(), any());
    }

    @Test
    void delete_notifiesBookmarkers_thenRemovesEventFromAllBookmarks() {
        CapoEvent event = existing(TODAY.plusDays(1));
        when(repo.findByIdAndCreatorId("ev1", "owner")).thenReturn(Optional.of(event));

        service.deleteById("owner", "ev1");

        verify(notifications).notifyBookmarkers(event, NotificationType.EVENT_DELETED);
        verify(repo).deleteById("ev1");
        verify(bookmarkCleanup).removeEventIdsFromAllBookmarkLists(List.of("ev1"));
    }

    @Test
    void delete_ofForeignEvent_throwsNotFound() {
        when(repo.findByIdAndCreatorId("ev1", "attacker")).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () -> service.deleteById("attacker", "ev1"));
        verify(repo, never()).deleteById(any());
    }

    @Test
    void getById_hidesExpiredEvents() {
        when(repo.findById("old")).thenReturn(Optional.of(existing(TODAY.minusDays(5)).withId("old")));
        when(repo.findById("ev1")).thenReturn(Optional.of(existing(TODAY.plusDays(1))));

        assertNull(service.getById("old"));
        assertEquals("ev1", service.getById("ev1").id());
    }
}
