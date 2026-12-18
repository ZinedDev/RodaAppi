package org.example.backend.testsupport;

import org.example.backend.models.AppUser;
import org.example.backend.repositories.AppUserRepository;
import org.example.backend.services.UsernameRules;

// Legt Nutzer mit selbst gewähltem Nutzernamen an (ohne den dürfen sie keine Events anlegen)
public final class TestUsers {

    private TestUsers() {
    }

    public static void withUsername(AppUserRepository repo, String userId, String username) {
        repo.save(AppUser.builder().id(userId).username(username).usernameKey(UsernameRules.key(username)).build());
    }
}
