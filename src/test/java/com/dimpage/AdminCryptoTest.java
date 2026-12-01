package com.dimpage;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
class AdminCryptoTest {
    @Test void publishedRfc6238Sha1VectorsAndWindowReplayRules() {
        byte[] seed="12345678901234567890".getBytes(StandardCharsets.US_ASCII);
        long[] times={59,1111111109,1111111111,1234567890,2000000000,20000000000L};String[] codes={"94287082","07081804","14050471","89005924","69279037","65353130"};
        for(int i=0;i<times.length;i++)assertEquals(codes[i],AdminTotp.code(seed,times[i]/30,8));
        long now=1111111111L*1000,counter=now/30000;String code=AdminTotp.code(seed,counter,6);
        assertEquals(counter,AdminTotp.match(seed,code,now,-1));assertEquals(-1,AdminTotp.match(seed,code,now,counter));
        assertEquals(counter+1,AdminTotp.match(seed,AdminTotp.code(seed,counter+1,6),now,-1));assertEquals(-1,AdminTotp.match(seed,AdminTotp.code(seed,counter+2,6),now,-1));assertEquals(-1,AdminTotp.match(seed,"12345",now,-1));
    }
    @Test void cipherBindsOwnerAndVersionAndRejectsTamperOrWrongKey() {
        String key=Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.US_ASCII));var cipher=new AdminMfaCipher(key);byte[] seed=AdminTotp.newSeed();
        String a=cipher.encrypt("actor-a",seed),b=cipher.encrypt("actor-a",seed);assertNotEquals(a,b);assertArrayEquals(seed,cipher.decrypt("actor-a",a));assertFalse(a.contains(AdminTotp.encode(seed)));
        assertThrows(ResponseStatusException.class,()->cipher.decrypt("actor-b",a));assertThrows(ResponseStatusException.class,()->cipher.decrypt("actor-a",a.substring(0,a.length()-2)+"AA"));assertThrows(ResponseStatusException.class,()->cipher.decrypt("actor-a",a.replace("v1.","v2.")));
        assertThrows(ResponseStatusException.class,()->new AdminMfaCipher("").encrypt("actor-a",seed));assertThrows(IllegalStateException.class,()->new AdminMfaCipher("wrong"));
        assertThrows(ResponseStatusException.class,()->new AdminMfaCipher(Base64.getEncoder().encodeToString(new byte[32])).decrypt("actor-a",a));
        assertEquals(26,AdminTotp.recoveryCode().length());
    }
}
