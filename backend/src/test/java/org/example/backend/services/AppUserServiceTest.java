package org.example.backend.services;

import org.example.backend.models.AppUser;
import org.example.backend.repositories.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class AppUserServiceTest {

    AppUserRepository appUserRepository = Mockito.mock(AppUserRepository.class);
    AppUserService appUserService = new AppUserService(appUserRepository);

    AppUser testUser1 = new AppUser("1", "chiko", List.of("2"), List.of("3"));


    @Test
    void getMe_shouldReturnNull() {

        when(appUserRepository.findById("0")).thenReturn(Optional.empty());

        AppUser expectedUser = appUserService.getMe("0");

        assertNull(expectedUser);
    }

    @Test
    void getMe_shouldReturnGivenAppUser() {

        AppUser givenUser = testUser1;
        when(appUserRepository.findById("1")).thenReturn(Optional.of(givenUser));

        AppUser expectedUser = appUserService.getMe("1");

        assertNotNull(expectedUser);
        assertEquals(expectedUser, givenUser);
    }

    @Test
    void ensureUserExists_shouldCreateUser_whenNotInRepo() {

        when(appUserRepository.findById("42")).thenReturn(Optional.empty());
        when(appUserRepository.save(Mockito.any(AppUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AppUser created = appUserService.ensureUserExists("42", "Mestre");

        assertEquals("42", created.id());
        assertEquals("Mestre", created.username());
        Mockito.verify(appUserRepository).save(Mockito.any(AppUser.class));
    }

    @Test
    void ensureUserExists_shouldNotOverwriteExistingUser() {

        when(appUserRepository.findById("1")).thenReturn(Optional.of(testUser1));

        AppUser existing = appUserService.ensureUserExists("1", "other name");

        assertEquals(testUser1, existing);
        Mockito.verify(appUserRepository, Mockito.never()).save(Mockito.any(AppUser.class));
    }

    @Test
    void ensureUserExists_shouldThrow_whenIdIsBlank() {
        assertThrows(IllegalArgumentException.class, () -> appUserService.ensureUserExists(" ", "x"));
    }
}
