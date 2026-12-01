package com.dimpage;

import java.security.Principal;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class AuthController {
    private final AuthService service;
    private final WorkspaceMapper users;
    private final AuthMapper auth;
    private final String mailMode;

    public AuthController(AuthService service, WorkspaceMapper users, AuthMapper auth,
            @Value("${dimpage.mail.mode:file}") String mailMode) {
        this.service = service; this.users = users; this.auth = auth; this.mailMode = mailMode;
    }
    @GetMapping("/api/auth/config")
    public Map<String, Object> config() {
        return Map.of("emailVerificationRequired", true, "delivery", mailMode,"legalVersion","2026-12-01");
    }
    @PostMapping("/api/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, Object> register(@RequestBody Map<String, String> body) {
        try {
            service.register(body);
        } catch (org.springframework.dao.DuplicateKeyException exception) {
            // Concurrent requests for one email receive the same public response.
        }
        return Map.of("requiresVerification", true);
    }
    @PostMapping("/api/auth/verify")
    public Map<String, String> verify(@RequestBody Map<String, String> body) {
        service.verify(body.get("token")); return Map.of("status", "verified");
    }
    @PostMapping("/api/auth/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resend(@RequestBody Map<String, String> body) { service.requestLink(body.get("email"), "VERIFY"); }
    @PostMapping("/api/auth/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgot(@RequestBody Map<String, String> body) { service.requestLink(body.get("email"), "RESET"); }
    @PostMapping("/api/auth/reset-password")
    public Map<String, String> reset(@RequestBody Map<String, String> body) {
        service.reset(body.get("token"), body.get("password")); return Map.of("status", "reset");
    }
    @PostMapping("/api/auth/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void change(Principal principal, @RequestBody Map<String, String> body) {
        service.changePassword(users.findUser(principal.getName()), body);
    }
    @PostMapping("/api/auth/revoke-sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(Principal principal) { service.revoke(users.findUser(principal.getName())); }
    @GetMapping("/api/auth/events")
    public List<Map<String, Object>> events(Principal principal) {
        return auth.events(users.findUser(principal.getName()).get("id").toString());
    }
}
