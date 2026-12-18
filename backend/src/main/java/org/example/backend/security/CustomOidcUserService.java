package org.example.backend.security;

import lombok.RequiredArgsConstructor;
import org.example.backend.services.AppUserService;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

// Login über OpenID Connect (Google): legt den AppUser beim ersten Login an (nur mit der Konto-Nummer, ohne Namen)
@Service
@RequiredArgsConstructor
public class CustomOidcUserService extends OidcUserService {

    private final AppUserService appUserService;

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = super.loadUser(userRequest);
        appUserService.ensureUserExists(oidcUser.getName());
        return oidcUser;
    }
}
