package com.dimpage;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.filter.OncePerRequestFilter;

/** Bounds repeated authentication attempts without logging credentials. */
public class LoginRateLimitFilter extends OncePerRequestFilter {
    private record Window(long start, int count) {}
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if ("POST".equals(request.getMethod()) && java.util.Set.of("/api/login", "/api/account/deletion", "/api/mfa/challenge", "/api/mfa/enroll", "/api/mfa/confirm", "/api/mfa/disable", "/api/mfa/recovery-codes", "/api/register", "/api/auth/resend", "/api/auth/forgot-password", "/api/auth/verify", "/api/auth/reset-password", "/api/exports", "/api/imports/preview", "/api/imports/inspect", "/api/admin/auth/enroll", "/api/admin/auth/confirm", "/api/admin/auth/verify", "/api/admin/auth/recovery-codes").contains(request.getServletPath())) {
            long now = System.currentTimeMillis();
            windows.entrySet().removeIf(entry -> now - entry.getValue().start() > 900_000);
            Window current = windows.compute(request.getRemoteAddr() + ":" + request.getServletPath(), (key, previous) ->
                previous == null ? new Window(now, 1) : new Window(previous.start(), previous.count() + 1));
            if (current.count() > 30) {
                response.setHeader("Retry-After", "900");
                response.sendError(429);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
