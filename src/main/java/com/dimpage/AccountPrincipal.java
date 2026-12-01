package com.dimpage;

import java.util.List;
import java.util.Map;
import org.springframework.security.core.userdetails.User;

public class AccountPrincipal extends User {
    private final long sessionVersion;
    private final String ownerId;

    public AccountPrincipal(Map<String, Object> user) {
        super(user.get("email").toString(), user.get("passwordHash").toString(),
            user.get("verifiedAt") != null && "ACTIVE".equals(user.get("status")),
            true, true, true, isOperator(user) ? List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_OPERATOR")) : List.of());
        sessionVersion = ((Number) user.get("sessionVersion")).longValue();
        ownerId = user.get("id").toString();
    }
    public static boolean isOperator(Map<String,Object> user){Object value=user.get("operator");return Boolean.TRUE.equals(value)||(value instanceof Number n&&n.intValue()==1);}
    public long sessionVersion() { return sessionVersion; }
    public String ownerId() { return ownerId; }
}
