package com.portfolio.gateway.filter;

import com.portfolio.common.security.jwt.AccessTokenClaims;
import com.portfolio.common.security.jwt.AccessTokenVerifier;
import com.portfolio.gateway.security.IdentitySessionClient;
import com.portfolio.gateway.web.ProblemResponses;
import com.portfolio.gateway.web.ProjectsRestAccess;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class ProjectsRestAuthzFilter extends OncePerRequestFilter implements Ordered {

    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 40;

    private final AccessTokenVerifier accessTokenVerifier;
    private final IdentitySessionClient identitySessionClient;
    private final ProblemResponses problems;

    public ProjectsRestAuthzFilter(
            AccessTokenVerifier accessTokenVerifier,
            IdentitySessionClient identitySessionClient,
            ProblemResponses problems) {
        this.accessTokenVerifier = accessTokenVerifier;
        this.identitySessionClient = identitySessionClient;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = requestPath(request);
        if (!ProjectsRestAccess.matchesProjectsApi(path) || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        Optional<String> operation = ProjectsRestAccess.operation(request.getMethod(), path);
        if (operation.isEmpty()) {
            problems.write(
                    response,
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "Unsupported method or path for /api/v1/projects");
            return;
        }

        String rawToken = bearerToken(request);
        if (rawToken == null) {
            problems.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required");
            return;
        }

        AccessTokenClaims claims;
        try {
            claims = accessTokenVerifier.verify(rawToken);
        } catch (IllegalArgumentException ex) {
            problems.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid or expired access token");
            return;
        }

        if (claims.jti() == null || claims.jti().isBlank()) {
            problems.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Access token has no jti");
            return;
        }

        if (!identitySessionClient.isSessionActive(rawToken)) {
            problems.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Access session is not active");
            return;
        }

        if (!ProjectsRestAccess.isAllowed(request.getMethod(), path, claims.role())) {
            problems.write(
                    response,
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "Role " + claims.role() + " is not allowed to perform " + operation.get());
            return;
        }

        chain.doFilter(request, response);
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

    private static String bearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || header.isBlank()) {
            return null;
        }
        String value = header.trim();
        if (value.length() < 8 || !value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        String token = value.substring(7).trim();
        return token.isEmpty() ? null : token;
    }

    private static String requestPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}
