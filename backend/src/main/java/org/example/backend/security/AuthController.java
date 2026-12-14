package org.example.backend.security;

import org.example.backend.models.AppUser;
import org.example.backend.services.AppUserService;
import org.example.backend.dto.LoginProviderDto;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String NOT_CONFIGURED = "not-configured";

    private final AppUserService appUserService;
    private final List<LoginProviderDto> loginProviders;

    public AuthController(AppUserService appUserService, ObjectProvider<InMemoryClientRegistrationRepository> registrations) {
        this.appUserService = appUserService;

        // nur Anbieter anbieten, für die echte Zugangsdaten hinterlegt sind
        List<LoginProviderDto> providers = new ArrayList<>();
        InMemoryClientRegistrationRepository repository = registrations.getIfAvailable();
        if (repository != null) {
            for (ClientRegistration registration : repository) {
                if (!NOT_CONFIGURED.equals(registration.getClientId())) {
                    providers.add(new LoginProviderDto(registration.getRegistrationId(), registration.getClientName()));
                }
            }
        }
        // Google zuerst, falls mehrere eingerichtet sind
        providers.sort(Comparator.comparing(p -> !"google".equals(p.id())));
        this.loginProviders = List.copyOf(providers);
    }

    /** Welche Login-Anbieter (Google, GitHub) auf diesem Server eingerichtet sind. */
    @GetMapping("/providers")
    public List<LoginProviderDto> getLoginProviders() {
        return loginProviders;
    }

    @GetMapping
    public ResponseEntity<AppUser> getMe(@AuthenticationPrincipal OAuth2User user) {

        String userId = CurrentUser.idOrNull(user);
        if(userId == null){
            return ResponseEntity.badRequest().build();
        }

        AppUser foundUser = appUserService.getMe(userId);
        if(foundUser == null){
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(foundUser);
    }
}
