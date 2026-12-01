package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class VaultEnvelopeTest {
    private String bytes(int size) { return Base64.getEncoder().encodeToString(new byte[size]); }
    private Map<String,Object> master() {
        return Map.of("kdf","PBKDF2-SHA256","iterations",600000,"salt",bytes(16),"iv",bytes(12),"ciphertext",bytes(48));
    }
    private Map<String,Object> valid() {
        return new HashMap<>(Map.of("version",2,"master",master(),"recovery",Map.of("iv",bytes(12),"ciphertext",bytes(48)),
            "iv",bytes(12),"ciphertext",bytes(32)));
    }
    @Test
    void acceptsCurrentAndLegacyEncryptedEnvelopes() {
        assertDoesNotThrow(()->VaultEnvelope.validate(null));
        assertDoesNotThrow(()->VaultEnvelope.validate(valid()));
        var legacy=new HashMap<>(master()); legacy.put("version",1);
        assertDoesNotThrow(()->VaultEnvelope.validate(legacy));
    }
    @Test
    void refusesPlaintextFieldsAndRecoveryCodes() {
        var envelope=valid();envelope.put("secret","plain-text-fixture");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->VaultEnvelope.validate(envelope));
        envelope.remove("secret");envelope.put("recoveryCode","fixture");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->VaultEnvelope.validate(envelope));
    }
    @Test
    void refusesUnknownVersionsAndMalformedCryptoParameters() {
        var envelope=valid();envelope.put("version",99);
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->VaultEnvelope.validate(envelope));
        envelope.put("version",2);envelope.put("iv",bytes(8));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->VaultEnvelope.validate(envelope));
        envelope.put("iv",bytes(12));
        var invalid=new HashMap<>(master());invalid.put("iterations",1);envelope.put("master",invalid);
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->VaultEnvelope.validate(envelope));
    }
}
