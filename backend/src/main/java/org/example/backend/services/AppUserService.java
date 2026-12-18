package org.example.backend.services;

import org.example.backend.models.AppUser;
import org.example.backend.moderation.ProtectedNames;
import org.example.backend.moderation.WordFilter;
import org.example.backend.repositories.AppUserRepository;
import org.example.backend.services.UsernameRejectedException.Reason;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

@Service
public class AppUserService {

    // so lange muss man warten, bis man seinen Nutzernamen erneut ändern darf
    public static final int DAYS_BETWEEN_USERNAME_CHANGES = 30;

    private final AppUserRepository appUserRepository;
    private final UsernameRules usernameRules;
    private final Clock clock;

    public AppUserService(AppUserRepository appUserRepository, WordFilter wordFilter, ProtectedNames protectedNames, Clock clock) {
        this.appUserRepository = appUserRepository;
        this.usernameRules = new UsernameRules(wordFilter, protectedNames);
        this.clock = clock;
    }

    public AppUser getMe(String id) {
        return appUserRepository.findById(id).orElse(null);
    }

    /** Legt den Nutzer beim ersten Login an (nur mit der Konto-Nummer); bestehende Nutzer bleiben unverändert. */
    public AppUser ensureUserExists(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("cannot create user without id");
        }
        return appUserRepository.findById(id)
                .orElseGet(() -> appUserRepository.save(AppUser.builder().id(id).build()));
    }

    public boolean hasUsername(String id) {
        return appUserRepository.findById(id).map(AppUser::username).filter(name -> !name.isBlank()).isPresent();
    }

    /** Ab wann der Nutzer seinen Namen wieder ändern darf; null = sofort. */
    public LocalDateTime usernameChangeAllowedFrom(AppUser user) {
        if (user == null || user.username() == null || user.usernameChangedAt() == null) {
            return null;
        }
        LocalDateTime allowedFrom = user.usernameChangedAt().plusDays(DAYS_BETWEEN_USERNAME_CHANGES);
        return allowedFrom.isAfter(LocalDateTime.now(clock)) ? allowedFrom : null;
    }

    /** Setzt den öffentlichen Nutzernamen; wirft UsernameRejectedException, wenn er nicht geht. */
    public AppUser setUsername(String id, String wanted) {
        UsernameRules.Problem problem = usernameRules.check(wanted);
        if (problem != null) {
            throw new UsernameRejectedException(Reason.valueOf(problem.name()));
        }
        String name = UsernameRules.clean(wanted);
        String key = UsernameRules.key(name);

        AppUser user = ensureUserExists(id);
        if (name.equals(user.username())) {
            return user;
        }
        // nur die Schreibweise ändern (formiga → Formiga) ist jederzeit erlaubt
        boolean sameName = key.equals(user.usernameKey());
        if (!sameName && usernameChangeAllowedFrom(user) != null) {
            throw new UsernameRejectedException(Reason.TOO_SOON);
        }
        if (!sameName && appUserRepository.existsByUsernameKey(key)) {
            throw new UsernameRejectedException(Reason.TAKEN);
        }

        LocalDateTime changedAt = sameName ? user.usernameChangedAt() : LocalDateTime.now(clock);
        try {
            return appUserRepository.save(user.withUsername(name).withUsernameKey(key).withUsernameChangedAt(changedAt));
        } catch (DuplicateKeyException _) {
            // jemand anderes war im selben Moment schneller (eindeutiger Index in der Datenbank)
            throw new UsernameRejectedException(Reason.TAKEN);
        }
    }

    /** Nutzernamen zu den angegebenen Konto-Nummern (für die Anzeige bei Events). */
    public Map<String, String> usernamesOf(Collection<String> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return StreamSupport.stream(appUserRepository.findAllById(ids).spliterator(), false)
                .filter(user -> user.username() != null)
                .collect(Collectors.toMap(AppUser::id, AppUser::username, (a, b) -> a));
    }

    public String usernameOf(String id) {
        return id == null ? null : usernamesOf(List.of(id)).get(id);
    }
}
