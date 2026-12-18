package org.example.backend.security;


import lombok.RequiredArgsConstructor;
import org.example.backend.services.AppUserService;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

// Login über Anbieter ohne OpenID Connect (GitHub): legt den AppUser beim ersten Login an (nur mit der Konto-Nummer, ohne Namen)
@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final AppUserService appUserService;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(userRequest);
        appUserService.ensureUserExists(oAuth2User.getName());
        return oAuth2User;
    }
}
