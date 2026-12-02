package com.dimpage;

import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Controller
public class WorkspaceController {
    private final WorkspaceMapper mapper;
    private final PageService pages;
    private final ObjectMapper json = new ObjectMapper();

    public WorkspaceController(WorkspaceMapper mapper, PageService pages) {
        this.pages = pages;
        this.mapper = mapper;
    }

    @GetMapping({"/", "/login", "/register", "/forgot-password", "/admin", "/portal/{portal}"})
    public String index() { return "index"; }

    @GetMapping("/api/csrf")
    @ResponseBody
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken(), "headerName", token.getHeaderName());
    }

    private Map<String, Object> owner(Principal principal) {
        return mapper.findUser(principal.getName());
    }

    @GetMapping("/api/me")
    @ResponseBody
    public Map<String, Object> me(Principal principal) {
        var user = owner(principal);
        return Map.of("id", user.get("id"), "name", user.get("name"), "email", user.get("email"), "operator", AccountPrincipal.isOperator(user));
    }

    @GetMapping("/api/workspace")
    @ResponseBody
    public Map<String, Object> load(Principal principal) {
        return pages.snapshot(owner(principal).get("id").toString());
    }

    @PutMapping("/api/workspace")
    @ResponseBody
    public Map<String, Long> save(Principal principal, @RequestBody Map<String, Object> body) {
        if (!(body.get("revision") instanceof Number revision) || !(body.get("data") instanceof Map<?, ?> data)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        String payload = json.writeValueAsString(data);
        if (payload.length() > 2_000_000) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        validateIdentifiers(data);
        if (revision.longValue()<0 || revision.doubleValue()!=revision.longValue()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (Integer.valueOf(2).equals(body.get("protocolVersion"))) {
            @SuppressWarnings("unchecked") var incoming = (Map<String,Object>) data;
            return pages.saveMetadata(owner(principal).get("id").toString(), revision.longValue(), incoming);
        }
        VaultEnvelope.validate(data.get("vault"));
        validateTree(data);
        int updated = mapper.save(owner(principal).get("id").toString(), revision.longValue(), payload);
        if (updated == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "다른 탭에서 변경되었습니다. 현재 내용을 내보낸 뒤 다시 불러오세요.");
        return Map.of("revision", revision.longValue() + 1);
    }

    private void validateIdentifiers(Object value) {
        if (value instanceof Map<?, ?> map) {
            for (var entry : map.entrySet()) {
                if (Set.of("id", "parent", "space", "page").contains(entry.getKey())
                        && entry.getValue() != null
                        && (!(entry.getValue() instanceof String identifier)
                            || !identifier.matches("[A-Za-z0-9_-]{0,100}"))) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "잘못된 리소스 ID");
                }
                validateIdentifiers(entry.getValue());
            }
        } else if (value instanceof List<?> list) {
            for (Object item : list) validateIdentifiers(item);
        }
    }

    private void validateTree(Map<?, ?> data) {
        if (!(data.get("pages") instanceof List<?> pages)) return;
        Map<String, Map<?, ?>> tree = new HashMap<>();
        for (Object item : pages) {
            if (!(item instanceof Map<?, ?> page) || !(page.get("id") instanceof String id) || tree.put(id, page) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 형식 오류");
            }
        }
        for (var page : tree.values()) {
            Set<String> visited = new HashSet<>();
            Map<?, ?> cursor = page;
            while (cursor != null) {
                if (!visited.add(cursor.get("id").toString())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "순환 참조");
                Object parent = cursor.get("parent");
                if (parent == null || parent.toString().isEmpty()) break;
                cursor = tree.get(parent.toString());
                if (cursor == null || !Objects.equals(cursor.get("space"), page.get("space"))) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "잘못된 상위 페이지");
                }
            }
        }
    }
}
