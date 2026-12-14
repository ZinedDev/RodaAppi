package org.example.backend.services;

import lombok.RequiredArgsConstructor;
import org.example.backend.models.AppUser;
import org.example.backend.repositories.AppUserRepository;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AppUserService {

    private final AppUserRepository appUserRepository;

    public AppUser getMe(String id) {
        return appUserRepository.findById(id).orElse(null);
    }

    /** Legt den Nutzer beim ersten Login an; bestehende Nutzer bleiben unverändert. */
    public AppUser ensureUserExists(String id, String username) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("cannot create user without id");
        }
        return appUserRepository.findById(id)
                .orElseGet(() -> appUserRepository.save(AppUser.builder().id(id).username(username).build()));
    }
}
