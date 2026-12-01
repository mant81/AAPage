package com.dimpage;

import java.security.*;
import java.time.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import org.bouncycastle.util.encoders.Base32;

final class AdminTotp {
    private static final SecureRandom RANDOM=new SecureRandom();
    private AdminTotp(){}
    static byte[] newSeed(){byte[] seed=new byte[20];RANDOM.nextBytes(seed);return seed;}
    static String encode(byte[] bytes){return Base32.toBase32String(bytes).replace("=","").toUpperCase(Locale.ROOT);}
    static String code(byte[] secret,long counter,int digits) {
        try{var generator=new TimeBasedOneTimePasswordGenerator(Duration.ofSeconds(30),digits,"HmacSHA1");return String.format(Locale.ROOT,"%0"+digits+"d",generator.generateOneTimePassword(new SecretKeySpec(secret,"HmacSHA1"),Instant.ofEpochSecond(counter*30)));}
        catch(GeneralSecurityException exception){throw new IllegalStateException("인증앱 코드를 확인할 수 없습니다.");}
    }
    static long match(byte[] seed,String code,long now,long used) {
        if(code==null||!code.matches("[0-9]{6}"))return -1;
        long center=Math.floorDiv(now,30000),matched=-1;
        for(long counter=Math.max(0,center-1);counter<=center+1;counter++)if(MessageDigest.isEqual(code(seed,counter,6).getBytes(java.nio.charset.StandardCharsets.US_ASCII),code.getBytes(java.nio.charset.StandardCharsets.US_ASCII))&&counter>used)matched=counter;
        return matched;
    }
    static String recoveryCode(){byte[] bytes=new byte[16];RANDOM.nextBytes(bytes);try{return encode(bytes);}finally{Arrays.fill(bytes,(byte)0);}}
}
