package org.example.backend.security;


import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.time.Duration;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    // Adresse des Frontends, z. B. http://localhost:5173 lokal oder die echte Domain in Produktion
    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    // so lange bleibt man nach dem Login angemeldet (ohne Login verfallen Sitzungen schon nach 30 Minuten)
    @Value("${app.session.logged-in-timeout:14d}")
    private Duration loggedInTimeout;

    // nach erfolgreichem Login: Sitzung verlängern und zurück zur App
    private AuthenticationSuccessHandler loginSuccessHandler() {
        SimpleUrlAuthenticationSuccessHandler toFrontend = new SimpleUrlAuthenticationSuccessHandler(frontendUrl);
        toFrontend.setAlwaysUseDefaultTargetUrl(true);
        return (request, response, authentication) -> {
            HttpSession session = request.getSession();
            session.setMaxInactiveInterval((int) Math.min(Integer.MAX_VALUE, loggedInTimeout.toSeconds()));
            toFrontend.onAuthenticationSuccess(request, response, authentication);
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) {
        http
                // CSRF-Schutz für die Single-Page-App: Token kommt als Cookie XSRF-TOKEN,
                // Axios schickt es automatisch als Header X-XSRF-TOKEN zurück
                .csrf(csrf -> csrf
                        .spa()
                        // reine Suchanfrage ohne Änderungen; wird beim ersten Seitenaufruf evtl. vor dem Token-Cookie gesendet
                        .ignoringRequestMatchers(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/capoevent/filters/search")))
                .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class)
                .authorizeHttpRequests(a -> a
                        // öffentlich lesbar
                        .requestMatchers(HttpMethod.GET, "/api/auth", "/api/auth/providers", "/api/health").permitAll()
                        // die eigenen Grenzen sind nur mit Login abrufbar (muss vor der allgemeinen Regel stehen)
                        .requestMatchers(HttpMethod.GET, "/api/capoevent/limits").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/capoevent", "/api/capoevent/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/images/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/capoevent/filters/search").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/geodata/**").permitAll()

                        // nur für eingeloggte Nutzer
                        .requestMatchers(HttpMethod.PUT, "/api/auth/username").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/capoevent").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/capoevent/*").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/capoevent/*/report").authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/capoevent/*").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/images").authenticated()
                        .requestMatchers("/api/bookmarks", "/api/bookmarks/**").authenticated()
                        .requestMatchers("/api/notifications", "/api/notifications/**").authenticated()

                        // alles andere unter /api ist gesperrt, bis es ausdrücklich freigegeben wird
                        .requestMatchers("/api/**").denyAll()

                        // Login-Ablauf, Fehlerseite und später das ausgelieferte Frontend
                        .anyRequest().permitAll())
                // API-Aufrufe ohne Login bekommen 401 statt einer Weiterleitung zur Login-Seite
                .exceptionHandling(e -> e.defaultAuthenticationEntryPointFor(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.withDefaults().matcher("/api/**")))
                // Logout per POST mit CSRF-Token, damit fremde Seiten niemanden ausloggen können
                .logout(l -> l
                        .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/auth/logout"))
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .oauth2Login(o -> o
                        .successHandler(loginSuccessHandler())
                        // abgebrochener oder fehlgeschlagener Login führt zurück zur App statt auf eine Fehlerseite
                        .failureUrl(frontendUrl + "?loginError"));
        return http.build();
    }
}
