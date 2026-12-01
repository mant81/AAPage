package com.dimpage;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final WorkspaceMapper users;
    private final AuthMapper auth;
    private final PasswordEncoder passwords;
    private final MailDelivery mail;
    private final String baseUrl;
    private final SecureRandom random = new SecureRandom();

    public AuthService(WorkspaceMapper users, AuthMapper auth, PasswordEncoder passwords, MailDelivery mail,
            @Value("${dimpage.base-url:http://localhost:3000}") String baseUrl) {
        this.users = users; this.auth = auth; this.passwords = passwords; this.mail = mail;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    public String email(String value) {
        String email = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 254 || !email.matches("^[^\\s@\\r\\n]+@[^\\s@\\r\\n]+\\.[^\\s@\\r\\n]+$")) fail("이메일 형식을 확인하세요.");
        return email;
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 12 || password.length() > 128) fail("비밀번호는 12~128자로 입력하세요.");
    }

    @Transactional
    public void register(Map<String, String> body) {
        if(!"true".equals(body.get("termsAccepted"))||!"true".equals(body.get("privacyAccepted"))||!"2026-12-01".equals(body.get("legalVersion")))fail("현재 이용약관과 개인정보 수집·이용 안내에 각각 동의하세요.");
        String email = email(body.get("email"));
        String name = Objects.toString(body.get("name"), "").trim();
        validatePassword(body.get("password"));
        if (name.isEmpty() || name.length() > 80) fail("이름은 1~80자로 입력하세요.");
        var existing = users.findUser(email);
        if (existing != null) {
            if (existing.get("verifiedAt") == null && "ACTIVE".equals(existing.get("status"))) issue(existing, "VERIFY");
            return;
        }
        String id = UUID.randomUUID().toString();
        users.insertUser(Map.of("id", id, "email", email, "name", name, "passwordHash", passwords.encode(body.get("password"))));
        var initial = new LinkedHashMap<String, Object>();
        initial.put("schemaVersion", 1);
        initial.put("spaces", List.of(Map.of("id", UUID.randomUUID().toString(), "name", "내 스페이스", "color", "purple")));
        for (String collection : List.of("pages", "tasks", "events", "notifications", "trash", "projects", "qas", "customers"))
            initial.put(collection, List.of());
        initial.put("vault", null);
        users.createWorkspace(id, new tools.jackson.databind.ObjectMapper().writeValueAsString(initial));
        issue(users.findUser(email), "VERIFY");
        audit(id, "REGISTER");
        audit(id, "TERMS_2026_12_01");audit(id, "PRIVACY_2026_12_01");
    }

    @Transactional
    public void requestLink(String email, String purpose) {
        var user = users.findUser(email(email));
        if (user == null || !"ACTIVE".equals(user.get("status"))) return;
        if ("VERIFY".equals(purpose) && user.get("verifiedAt") != null) return;
        issue(user, purpose);
    }

    private void issue(Map<String, Object> user, String purpose) {
        byte[] bytes = new byte[32]; random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String owner = user.get("id").toString();
        auth.lockUser(owner);
        auth.invalidateTokens(owner, purpose);
        auth.insertToken(Map.of("hash", hash(token), "owner", owner, "purpose", purpose,
            "expires", Timestamp.from(Instant.now().plusSeconds("VERIFY".equals(purpose) ? 86400 : 1800))));
        String query = "VERIFY".equals(purpose) ? "verify" : "reset";
        String title = "VERIFY".equals(purpose) ? "DIMPage 이메일 인증" : "DIMPage 비밀번호 재설정";
        try {
            mail.send(user.get("email").toString(), title,
                title + "\n\n" + baseUrl + "/?" + query + "=" + token +
                "\n\n링크는 한 번만 사용할 수 있습니다. 요청하지 않았다면 이 메일을 무시하세요.");
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "메일 발송이 지연되고 있습니다. 잠시 후 다시 시도하세요.");
        }
    }

    @Transactional
    public void verify(String token) {
        String owner = consume(token, "VERIFY");
        auth.verify(owner); audit(owner, "EMAIL_VERIFIED");
    }

    @Transactional
    public void reset(String token, String password) {
        validatePassword(password);
        String owner = consume(token, "RESET");
        auth.password(owner, passwords.encode(password));
        auth.invalidateTokens(owner, "RESET");
        audit(owner, "PASSWORD_RESET");
    }

    private String consume(String token, String purpose) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) fail("인증 링크가 만료되었거나 이미 사용되었습니다.");
        String hash = hash(token);
        var stored = auth.findToken(hash, purpose);
        if (stored == null) fail("인증 링크가 만료되었거나 이미 사용되었습니다.");
        auth.lockUser(stored.get("owner").toString());
        if (auth.consumeToken(hash) != 1) fail("인증 링크가 만료되었거나 이미 사용되었습니다.");
        return stored.get("owner").toString();
    }

    public void checkPassword(Map<String, Object> user, String password) {
        if (password == null || password.length() > 128 || !passwords.matches(password, user.get("passwordHash").toString()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "현재 비밀번호를 확인하세요.");
    }

    @Transactional
    public void changePassword(Map<String, Object> user, Map<String, String> body) {
        checkPassword(user, body.get("currentPassword")); validatePassword(body.get("newPassword"));
        String owner = user.get("id").toString();
        auth.password(owner, passwords.encode(body.get("newPassword")));
        auth.invalidateTokens(owner, "RESET"); audit(owner, "PASSWORD_CHANGED");
    }

    @Transactional
    public void revoke(Map<String, Object> user) {
        String owner = user.get("id").toString(); auth.revokeSessions(owner); audit(owner, "SESSIONS_REVOKED");
    }

    @Transactional
    public void login(String owner, String deviceId) {
        auth.lockUser(owner);
        String fingerprint = hash(deviceId);
        if (auth.findDevice(owner, fingerprint) == 0) {
            auth.insertDevice(owner, fingerprint);
            audit(owner, "LOGIN_NEW_DEVICE");
        } else {
            auth.touchDevice(owner, fingerprint);
        }
        audit(owner, "LOGIN");
    }

    public void audit(String owner, String action) {
        auth.audit(UUID.randomUUID().toString(), owner, action);
    }

    private String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }

    private void fail(String message) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
