package com.trustdesk.auth;

import com.trustdesk.common.GlobalExceptionHandler;
import com.trustdesk.common.Json;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** Requires "Authorization: Bearer &lt;token&gt;" on every /api/** route except login. */
@Component
public class AuthFilter extends OncePerRequestFilter {

    private final TokenService tokens;

    public AuthFilter(TokenService tokens) {
        this.tokens = tokens;
    }


    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/") || path.equals("/api/auth/login") || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        Optional<AuthUser> user = header != null && header.startsWith("Bearer ")
                ? tokens.verify(header.substring(7).trim()) : Optional.empty();
        if (user.isEmpty()) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(Json.write(GlobalExceptionHandler.body(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                    "Missing or invalid bearer token. POST /api/auth/login first.", List.of()).getBody()));
            return;
        }
        request.setAttribute(AuthUser.REQUEST_ATTRIBUTE, user.get());
        chain.doFilter(request, response);
    }
}
