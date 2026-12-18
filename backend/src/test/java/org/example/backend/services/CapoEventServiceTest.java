package org.example.backend.services;

import org.example.backend.dto.CapoEventRegDto;
import org.example.backend.enums.CapoEventEnumType;
import org.example.backend.enums.NotificationType;
import org.example.backend.models.CapoEvent;
import org.example.backend.moderation.ContentChecker;
import org.example.backend.moderation.WordFilter;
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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
    private final EventImageService images = Mockito.mock(EventImageService.class);
    private final AppUserService users = Mockito.mock(AppUserService.class);
    private final CapoEventService service = new CapoEventService(repo, bookmarkCleanup, notifications, images, users,
            new ContentChecker(WordFilter.fromResources()), Mockito.mock(org.example.backend.repositories.EventReportRepository.class), clock);

    private static CapoEventRegDto roda(LocalTime time, LocalDate... dates) {
        return new CapoEventRegDto("Roda", "desc", "", TestEvents.HAMBURG, CapoEventEnumType.RODA, List.of(dates), time, null);
    }

    private static CapoEventRegDto workshop(LocalDate endDate, LocalDate... dates) {
        return new CapoEventRegDto("Workshop", "desc", "", TestEvents.HAMBURG, CapoEventEnumType.WORKSHOP, List.of(dates), LocalTime.of(10, 0), endDate);
    }

    private CapoEvent existing(LocalDate... dates) {
        List<LocalDate> list = List.of(dates);
        LocalTime time = LocalTime.of(19, 0);
        return new CapoEvent("ev1", "owner", "Old title", "", "", TestEvents.HAMBURG, CapoEventEnumType.RODA, list, time, null,
                EventSchedule.expiresAt(CapoEventEnumType.RODA, list, time, null), LocalDateTime.of(2027, 1, 1, 8, 0), null);
    }

    @BeforeEach
    void setUp() {
        when(repo.save(any(CapoEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(images.isUsableBy(any(), any())).thenReturn(true);
    }

    @Test
    void create_series_isOneEventWithSortedDistinctDates_andCreatorFromLogin() {
        CapoEvent created = service.createCapoEvent("owner", roda(LocalTime.of(19, 0), TODAY.plusDays(14), TODAY.plusDays(7), TODAY.plusDays(14)));

        assertEquals(List.of(TODAY.plusDays(7), TODAY.plusDays(14)), created.dates());
        assertEquals("owner", created.creatorId());
        assertEquals(LocalTime.of(19, 0), created.startTime());
        // letzter Termin 19 Uhr + 6 Stunden (vorbei) + 24 Stunden
        assertEquals(TODAY.plusDays(14).atTime(19, 0).plusHours(30), created.expiresAt());
        verify(repo).save(any(CapoEvent.class));
    }

    @Test
    void create_roda_needsStartTime_andHasNoEndDate() {
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", roda(null, TODAY.plusDays(1))));

        CapoEventRegDto withEnd = roda(LocalTime.of(19, 0), TODAY.plusDays(1)).withEndDate(TODAY.plusDays(3));
        assertNull(service.createCapoEvent("owner", withEnd).endDate());
    }

    @Test
    void create_workshop_hasStartTime_andOptionalEndDate() {
        CapoEvent created = service.createCapoEvent("owner", workshop(TODAY.plusDays(3), TODAY.plusDays(1)));

        assertEquals(LocalTime.of(10, 0), created.startTime());
        assertEquals(TODAY.plusDays(3), created.endDate());
        // vorbei am Ende des letzten Tages, 24 Stunden später gelöscht
        assertEquals(TODAY.plusDays(5).atStartOfDay(), created.expiresAt());

        CapoEventRegDto withoutTime = workshop(null, TODAY.plusDays(1)).withStartTime(null);
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", withoutTime));
    }

    @Test
    void create_workshop_isNeverASeries_andRejectsInvalidEndDates() {
        LocalDate start = TODAY.plusDays(5);
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", workshop(start.minusDays(1), start)));
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", workshop(start.plusDays(32), start)));
        // mehrere Termine gibt es nur bei Rodas
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", workshop(null, start, start.plusDays(7))));
    }

    @Test
    void create_allowsTwoActiveRodasAndOneActiveWorkshopPerUser() {
        LocalTime time = LocalTime.of(19, 0);
        CapoEvent roda1 = existing(TODAY.plusDays(1)).withId("r1");
        CapoEvent roda2 = existing(TODAY.plusDays(2), TODAY.plusDays(9)).withId("r2");
        // schon beendet (gestern): zählt nicht mehr mit
        CapoEvent finished = existing(TODAY.minusDays(1)).withId("r0");
        when(repo.findAllByCreatorId("owner")).thenReturn(List.of(finished, roda1));

        // die zweite Roda und der erste Workshop gehen
        service.createCapoEvent("owner", roda(time, TODAY.plusDays(3)));
        CapoEvent workshop = service.createCapoEvent("owner", workshop(null, TODAY.plusDays(3)));

        when(repo.findAllByCreatorId("owner")).thenReturn(List.of(finished, roda1, roda2, workshop));
        assertThrows(ActiveLimitExceededException.class, () -> service.createCapoEvent("owner", roda(time, TODAY.plusDays(3))));
        assertThrows(ActiveLimitExceededException.class, () -> service.createCapoEvent("owner", workshop(null, TODAY.plusDays(4))));

        assertEquals(2, service.getLimits("owner").rodas());
        assertEquals(1, service.getLimits("owner").workshops());
        // jemand anderes ist davon nicht betroffen
        service.createCapoEvent("other", roda(time, TODAY.plusDays(3)));
    }

    @Test
    void update_cannotTurnARodaIntoASecondWorkshop() {
        CapoEvent roda = existing(TODAY.plusDays(1));
        CapoEvent workshop = service.createCapoEvent("owner", workshop(null, TODAY.plusDays(3)));
        when(repo.findByIdAndCreatorId("ev1", "owner")).thenReturn(Optional.of(roda));
        when(repo.findAllByCreatorId("owner")).thenReturn(List.of(roda, workshop));

        assertThrows(ActiveLimitExceededException.class, () -> service.updateCapoEvent("owner", "ev1", workshop(null, TODAY.plusDays(1))));
        // die Roda selbst zu ändern geht weiter
        service.updateCapoEvent("owner", "ev1", roda(LocalTime.of(20, 0), TODAY.plusDays(1)));
    }

    @Test
    void create_rejectsRodaThatIsAlreadyOver() {
        // heute 0 Uhr: um 6 Uhr vorbei, aber erst morgen 6 Uhr gelöscht. "Jetzt" ist 12 Uhr.
        // Früher wurde so etwas angenommen und zählte nie zum Limit.
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", roda(LocalTime.of(0, 0), TODAY)));
        verify(repo, never()).save(any(CapoEvent.class));
    }

    @Test
    void update_cannotReviveAFinishedRodaWhenTheLimitIsReached() {
        // gestern 19 Uhr: schon vorbei, wird aber noch ausgegraut gezeigt
        CapoEvent finished = existing(TODAY.minusDays(1));
        CapoEvent roda1 = existing(TODAY.plusDays(1)).withId("r1");
        CapoEvent roda2 = existing(TODAY.plusDays(2)).withId("r2");
        when(repo.findByIdAndCreatorId("ev1", "owner")).thenReturn(Optional.of(finished));
        when(repo.findAllByCreatorId("owner")).thenReturn(List.of(finished, roda1, roda2));

        // gleicher Typ, neue Termine in der Zukunft: das wäre eine dritte laufende Roda
        assertThrows(ActiveLimitExceededException.class,
                () -> service.updateCapoEvent("owner", "ev1", roda(LocalTime.of(19, 0), TODAY.minusDays(1), TODAY.plusDays(30))));
        verify(repo, never()).save(any(CapoEvent.class));
    }

    @Test
    void create_manyParallelRequests_stillRespectTheLimit() throws Exception {
        // eine kleine "Datenbank", die beim Speichern etwas Zeit braucht, damit sich parallele Anfragen überholen könnten
        List<CapoEvent> stored = new CopyOnWriteArrayList<>();
        when(repo.findAllByCreatorId("owner")).thenAnswer(invocation -> List.copyOf(stored));
        when(repo.save(any(CapoEvent.class))).thenAnswer(invocation -> {
            Thread.sleep(5);
            CapoEvent event = invocation.getArgument(0);
            stored.add(event);
            return event;
        });

        int requests = 20;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        for (int i = 0; i < requests; i++) {
            pool.submit(() -> {
                start.await();
                try {
                    service.createCapoEvent("owner", roda(LocalTime.of(19, 0), TODAY.plusDays(3)));
                } catch (ActiveLimitExceededException _) {
                    // erwartet für alle bis auf zwei
                }
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        pool.awaitTermination(10, TimeUnit.SECONDS);

        assertEquals(CapoEventService.MAX_ACTIVE_RODAS_PER_USER, stored.size());
    }

    @Test
    void create_rejectsPicturesThatTheUserDidNotUpload() {
        when(images.isUsableBy("/api/images/0123456789abcdef0123456789abcdef", "owner")).thenReturn(false);

        CapoEventRegDto withForeignPicture = roda(LocalTime.of(19, 0), TODAY.plusDays(1)).withThumbnail("/api/images/0123456789abcdef0123456789abcdef");
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", withForeignPicture));
    }

    @Test
    void create_rejectsPastDates_farFutureDates_andTooManyDates() {
        LocalTime time = LocalTime.of(19, 0);
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", roda(time, TODAY.minusDays(1))));
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", roda(time, TODAY.plusDays(CapoEventService.MAX_DAYS_IN_FUTURE + 1))));

        LocalDate[] tooMany = IntStream.rangeClosed(1, CapoEventService.MAX_DATES_PER_EVENT + 1).mapToObj(TODAY::plusDays).toArray(LocalDate[]::new);
        assertThrows(IllegalArgumentException.class, () -> service.createCapoEvent("owner", roda(time, tooMany)));

        verify(repo, never()).save(any(CapoEvent.class));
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

        assertNull(service.getById("old", null));
        assertEquals("ev1", service.getById("ev1", null).id());
    }
}
