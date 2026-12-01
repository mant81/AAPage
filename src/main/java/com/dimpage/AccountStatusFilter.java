package com.dimpage;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class AccountStatusFilter extends OncePerRequestFilter {
    private final WorkspaceMapper mapper;
    public AccountStatusFilter(WorkspaceMapper mapper) { this.mapper = mapper; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal principal) {
            var user = mapper.findUser(principal.getUsername());
            if (user == null || !"ACTIVE".equals(user.get("status")) || user.get("verifiedAt") == null
                    || ((Number) user.get("sessionVersion")).longValue() != principal.sessionVersion()) {
                SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) session.invalidate();
                if (request.getServletPath().startsWith("/api/")
                        && !java.util.Set.of("/api/csrf", "/api/auth/config", "/api/register",
                            "/api/auth/verify", "/api/auth/resend", "/api/auth/forgot-password",
                            "/api/auth/reset-password").contains(request.getServletPath())) {
                    response.sendError(401); return;
                }
            } else if ((request.getServletPath().equals("/admin") || request.getServletPath().startsWith("/api/admin/")) && !AccountPrincipal.isOperator(user)) {
                var session=request.getSession(false);if(session!=null)session.removeAttribute("DIMPage.adminGrant");
                response.sendError(403);return;
            }
        }
        chain.doFilter(request, response);
    }
}
