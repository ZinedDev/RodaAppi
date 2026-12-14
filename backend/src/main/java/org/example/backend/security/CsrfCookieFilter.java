package org.example.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Sorgt dafür, dass das CSRF-Token bei jeder Antwort als Cookie XSRF-TOKEN mitkommt,
 * damit das Frontend es beim nächsten POST/PUT/DELETE zurückschicken kann.
 */
public class CsrfCookieFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrfToken != null) {
            // lädt das (verzögerte) Token und schreibt dadurch das Cookie
            csrfToken.getToken();
        }
        filterChain.doFilter(request, response);
    }
}
