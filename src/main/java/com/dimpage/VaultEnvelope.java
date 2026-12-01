package com.dimpage;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Validates the storage boundary. Cryptographic authenticity is checked in the browser. */
final class VaultEnvelope {
    private VaultEnvelope() {}

    static void validate(Object value) {
        if (value == null) return;
        if (!(value instanceof Map<?, ?>)) fail();
        Map<?, ?> vault = (Map<?, ?>) value;
        if (Objects.equals(vault.get("version"), 1)) {
            keys(vault,Set.of("version","kdf","iterations","salt","iv","ciphertext"));
            kdf(vault);
            encrypted(vault,false);
        } else if (Objects.equals(vault.get("version"), 2)) {
            keys(vault,Set.of("version","master","recovery","iv","ciphertext"));
            Map<?, ?> master = object(vault.get("master"));
            keys(master,Set.of("kdf","iterations","salt","iv","ciphertext"));
            kdf(master);
            encrypted(master,true);
            Map<?, ?> recovery = object(vault.get("recovery"));
            keys(recovery,Set.of("iv","ciphertext"));
            encrypted(recovery,true);
            encrypted(vault,false);
        } else fail();
    }

    private static void kdf(Map<?, ?> value) {
        if (!"PBKDF2-SHA256".equals(value.get("kdf"))
                || !(value.get("iterations") instanceof Number count) || count.longValue()!=600000) fail();
        if (bytes(value.get("salt")).length!=16) fail();
    }

    private static void encrypted(Map<?, ?> value,boolean wrapper) {
        if (bytes(value.get("iv")).length!=12) fail();
        int length=bytes(value.get("ciphertext")).length;
        if (wrapper ? length!=48 : length<16) fail();
    }

    private static Map<?, ?> object(Object value) {
        if (!(value instanceof Map<?, ?>)) fail();
        return (Map<?, ?>) value;
    }

    private static void keys(Map<?, ?> value,Set<String> expected) {
        if (!value.keySet().equals(expected)) fail();
    }

    private static byte[] bytes(Object value) {
        if (!(value instanceof String)) fail();
        try { return Base64.getDecoder().decode((String) value); }
        catch (IllegalArgumentException exception) { fail(); return new byte[0]; }
    }

    private static void fail() {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"보관함은 지원되는 암호문 형식으로 저장해야 합니다.");
    }
}
