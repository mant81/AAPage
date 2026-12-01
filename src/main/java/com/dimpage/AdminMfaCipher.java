package com.dimpage;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AdminMfaCipher {
    private final SecretKey key;private final SecureRandom random=new SecureRandom();
    public AdminMfaCipher(@Value("${dimpage.admin.mfa-key:}") String configured) {
        if(configured.isBlank()){key=null;return;}
        try{byte[] raw=Base64.getDecoder().decode(configured);if(raw.length!=32)throw new IllegalArgumentException();key=new SecretKeySpec(raw,"AES");Arrays.fill(raw,(byte)0);}
        catch(IllegalArgumentException exception){throw new IllegalStateException("관리자 MFA 키는 Base64 형식의 32바이트 키여야 합니다.");}
    }
    public boolean available(){return key!=null;}
    private byte[] aad(String owner){return ("DIMPage:admin:mfa:v1:"+owner).getBytes(StandardCharsets.UTF_8);}
    public String encrypt(String owner,byte[] value) {
        if(!available())unavailable();
        try{byte[] iv=new byte[12];random.nextBytes(iv);var cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key,new GCMParameterSpec(128,iv));cipher.updateAAD(aad(owner));return "v1."+Base64.getUrlEncoder().withoutPadding().encodeToString(iv)+"."+Base64.getUrlEncoder().withoutPadding().encodeToString(cipher.doFinal(value));}
        catch(GeneralSecurityException exception){unavailable();return null;}
    }
    public byte[] decrypt(String owner,String stored) {
        if(!available())unavailable();
        try{String[] parts=stored.split("\\.");if(parts.length!=3||!parts[0].equals("v1"))throw new IllegalArgumentException();byte[] iv=Base64.getUrlDecoder().decode(parts[1]);if(iv.length!=12)throw new IllegalArgumentException();var cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));cipher.updateAAD(aad(owner));byte[] result=cipher.doFinal(Base64.getUrlDecoder().decode(parts[2]));if(result.length!=20){Arrays.fill(result,(byte)0);throw new IllegalArgumentException();}return result;}
        catch(GeneralSecurityException|IllegalArgumentException exception){unavailable();return null;}
    }
    private void unavailable(){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"관리자 인증 키 설정/무결성을 확인하세요.");}
}
