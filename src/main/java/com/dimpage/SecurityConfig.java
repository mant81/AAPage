package com.dimpage;

import java.util.List;
import java.util.Arrays;
import java.util.Base64;
import java.security.SecureRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    UserDetailsService users(WorkspaceMapper mapper) {
        return email -> {
            var user = mapper.findUser(email.trim().toLowerCase(java.util.Locale.ROOT));
            if (user == null) throw new UsernameNotFoundException("Invalid credentials");
            return new AccountPrincipal(user);
        };
    }

    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(type=org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
    SecurityFilterChain security(HttpSecurity http, WorkspaceMapper mapper, AuthService authService, MemberMfaService memberMfa, java.time.Clock clock,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookies) throws Exception {
        return http.addFilterAfter(new AccountStatusFilter(mapper),
                org.springframework.security.web.authentication.AnonymousAuthenticationFilter.class)
            .addFilterAfter(new MemberMfaFilter(clock),AccountStatusFilter.class)
            .addFilterBefore(new LoginRateLimitFilter(),
                org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class)
            .headers(headers -> headers.contentSecurityPolicy(policy -> policy.policyDirectives(
                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'")))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/health/live", "/health/ready", "/terms.html", "/privacy.html", "/third-party-notices.txt").permitAll()
                .requestMatchers("/portal/*", "/customer-portal.js", "/", "/login", "/register", "/forgot-password", "/app.css", "/reference.css", "/app.js", "/editor.js", "/calendar.js", "/private-workspace.js", "/data-transfer.js", "/admin.js", "/enhancements.js", "/collaboration.js", "/attachments.js", "/member-mfa.js", "/push.js", "/service-worker.js", "/manifest.webmanifest", "/offline.html", "/icons/dimpage.svg", "/api/csrf", "/api/register", "/api/auth/config", "/api/auth/verify", "/api/auth/resend", "/api/auth/forgot-password", "/api/auth/reset-password", "/error").permitAll()
                .requestMatchers("/api/admin/**", "/admin").hasRole("OPERATOR")
                .anyRequest().authenticated())
            .formLogin(form -> form.loginProcessingUrl("/api/login")
                .successHandler((req, res, auth) -> { var principal = (AccountPrincipal) auth.getPrincipal();
                    String deviceId = Arrays.stream(req.getCookies() == null ? new jakarta.servlet.http.Cookie[0] : req.getCookies())
                        .filter(cookie -> "DIMP_DEVICE".equals(cookie.getName()))
                        .map(jakarta.servlet.http.Cookie::getValue).filter(value -> value.matches("[A-Za-z0-9_-]{43}"))
                        .findFirst().orElseGet(() -> {
                            byte[] bytes = new byte[32]; new SecureRandom().nextBytes(bytes);
                            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
                        });
                    try {
                        authService.login(principal.ownerId(), deviceId);
                    } catch (RuntimeException exception) {
                        org.springframework.security.core.context.SecurityContextHolder.clearContext();
                        var session = req.getSession(false);
                        if (session != null) session.invalidate();
                        res.sendError(503, "로그인 보안 기록을 저장하지 못했습니다. 다시 시도하세요.");
                        return;
                    }
                    res.addHeader("Set-Cookie", ResponseCookie.from("DIMP_DEVICE", deviceId)
                        .httpOnly(true).secure(secureCookies).sameSite("Lax").path("/").maxAge(java.time.Duration.ofDays(30)).build().toString());
                    boolean mfaRequired=memberMfa.enabled(principal.ownerId());
                    if(mfaRequired)req.getSession().setAttribute(MemberMfaFilter.PENDING,clock.millis()+600000);
                    res.setContentType("application/json"); res.getWriter().write(mfaRequired?"{\"mfaRequired\":true}":"{}"); })
                .failureHandler((req, res, error) -> res.sendError(401, "이메일 인증 여부와 로그인 정보를 확인하세요.")))
            .logout(logout -> logout.logoutUrl("/api/logout")
                .logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
            .exceptionHandling(errors -> errors.authenticationEntryPoint((req, res, error) -> res.sendError(401)))
            .build();
    }
}
