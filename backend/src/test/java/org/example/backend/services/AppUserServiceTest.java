package org.example.backend.services;

import org.example.backend.models.AppUser;
import org.example.backend.moderation.ProtectedNames;
import org.example.backend.moderation.WordFilter;
import org.example.backend.repositories.AppUserRepository;
import org.example.backend.services.UsernameRejectedException.Reason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.dao.DuplicateKeyException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppUserServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 10, 12, 0);
    private final Clock clock = Clock.fixed(Instant.parse("2027-01-10T12:00:00Z"), ZoneOffset.UTC);

    AppUserRepository repo = Mockito.mock(AppUserRepository.class);
    AppUserService service = new AppUserService(repo, WordFilter.fromResources(), ProtectedNames.fromResources(), clock);

    private AppUser user(String name, LocalDateTime changedAt) {
        return AppUser.builder().id("1").username(name).usernameKey(name == null ? null : UsernameRules.key(name)).usernameChangedAt(changedAt).build();
    }

    private Reason rejection(String name) {
        return assertThrows(UsernameRejectedException.class, () -> service.setUsername("1", name)).reason();
    }

    @Test
    void ensureUserExists_createsUserWithoutAnyName() {
        when(repo.findById("42")).thenReturn(Optional.empty());
        when(repo.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AppUser created = service.ensureUserExists("42");

        assertEquals("42", created.id());
        assertNull(created.username());
    }

    @Test
    void ensureUserExists_doesNotOverwriteExistingUser_andNeedsAnId() {
        AppUser existing = user("Chiko", null);
        when(repo.findById("1")).thenReturn(Optional.of(existing));

        assertEquals(existing, service.ensureUserExists("1"));
        verify(repo, never()).save(any(AppUser.class));
        assertThrows(IllegalArgumentException.class, () -> service.ensureUserExists(" "));
    }

    @Test
    void setUsername_savesCleanedName_withKeyAndDate() {
        when(repo.findById("1")).thenReturn(Optional.of(user(null, null)));
        when(repo.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AppUser saved = service.setUsername("1", "  Formiga Preta  ");

        assertEquals("Formiga Preta", saved.username());
        assertEquals("formiga preta", saved.usernameKey());
        assertEquals(NOW, saved.usernameChangedAt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Formiga", "Gato_2", "Ana Júlia", "Çapoeira", "Zé.Pedro", "abc", "Professor Gato"})
    void validNames_areAccepted(String name) {
        when(repo.findById("1")).thenReturn(Optional.of(user(null, null)));
        when(repo.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));
        assertDoesNotThrow(() -> service.setUsername("1", name));
    }

    @Test
    void invalidNames_areRejectedWithReason() {
        assertEquals(Reason.TOO_SHORT, rejection("ab"));
        assertEquals(Reason.TOO_SHORT, rejection("   "));
        assertEquals(Reason.TOO_SHORT, rejection(null));
        assertEquals(Reason.TOO_LONG, rejection("a".repeat(21)));
        assertEquals(Reason.INVALID_CHARACTERS, rejection("Ana  Maria"));
        assertEquals(Reason.INVALID_CHARACTERS, rejection("hi<script>"));
        assertEquals(Reason.INVALID_CHARACTERS, rejection("12345"));
        assertEquals(Reason.INVALID_CHARACTERS, rejection("Аdmin")); // kyrillisches А
        assertEquals(Reason.INVALID_CHARACTERS, rejection("Roda 🥁"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Admin", "Rodaappi Team", "support_1", "System", "Arschloch", "F1ck you", "Puta",
            "Mestre Pequeno", "mestre joão-grande", "Grão-Mestre Bimba", "Pastinha", "CM Gato Preto",
            "MESTRE CURIÓ", "Mestra Janja", "Mestre Jean Grandi", "Mestre Formiga", "Contramestre Ana", "Mestrando Zé",
            "Gato Mestre", "Mtre Gato", "CM Formiga", "M.e.s.t.r.e Gato"})
    void reservedOffensiveAndProtectedNames_areNotAllowed(String name) {
        assertEquals(Reason.NOT_ALLOWED, rejection(name));
    }

    @Test
    void commonNicknames_withoutTitle_areStillAllowed() {
        when(repo.findById("1")).thenReturn(Optional.of(user(null, null)));
        when(repo.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));
        assertDoesNotThrow(() -> service.setUsername("1", "Pequeno"));
        assertDoesNotThrow(() -> service.setUsername("1", "Gato"));
        assertDoesNotThrow(() -> service.setUsername("1", "Marsch"));
    }

    @Test
    void takenName_isRejected_alsoWhenTheDatabaseNoticesItFirst() {
        when(repo.findById("1")).thenReturn(Optional.of(user(null, null)));
        when(repo.existsByUsernameKey("formiga")).thenReturn(true);
        assertEquals(Reason.TAKEN, rejection("Formiga"));

        when(repo.existsByUsernameKey("gato")).thenReturn(false);
        when(repo.save(any(AppUser.class))).thenThrow(new DuplicateKeyException("dup"));
        assertEquals(Reason.TAKEN, rejection("Gato"));
    }

    @Test
    void changingTheName_isAllowedOnlyEvery30Days_butChangingCaseIsAlwaysFine() {
        when(repo.findById("1")).thenReturn(Optional.of(user("formiga", NOW.minusDays(5))));
        when(repo.save(any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(Reason.TOO_SOON, rejection("Gato"));
        assertEquals("Formiga", service.setUsername("1", "Formiga").username());

        when(repo.findById("1")).thenReturn(Optional.of(user("formiga", NOW.minusDays(31))));
        assertEquals("Gato", service.setUsername("1", "Gato").username());
    }
}
