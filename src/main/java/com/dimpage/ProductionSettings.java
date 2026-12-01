package com.dimpage;

import java.net.URI;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;

@Configuration
@Profile("prod")
public class ProductionSettings {
    public ProductionSettings(Environment environment) {
        URI base;
        try { base = URI.create(environment.getRequiredProperty("dimpage.base-url")); }
        catch (IllegalArgumentException exception) {
            throw new IllegalStateException("운영 서비스 주소 형식을 확인하세요.");
        }
        if (!"https".equalsIgnoreCase(base.getScheme()) || base.getHost() == null
                || base.getUserInfo() != null || base.getQuery() != null || base.getFragment() != null) {
            throw new IllegalStateException("운영 인증 링크에는 인증 정보·쿼리가 없는 HTTPS 서비스 주소가 필요합니다.");
        }
        if (!environment.getProperty("server.servlet.session.cookie.secure",Boolean.class,false)) {
            throw new IllegalStateException("운영 세션에는 Secure 쿠키가 필요합니다.");
        }
        String adminKey=environment.getProperty("dimpage.admin.mfa-key", "");
        try { if(java.util.Base64.getDecoder().decode(adminKey).length!=32)throw new IllegalArgumentException(); }
        catch(IllegalArgumentException exception){throw new IllegalStateException("운영 관리자 MFA에는 별도 32바이트 암호화 키가 필요합니다.");}
        if (!"smtp".equals(environment.getProperty("dimpage.mail.mode"))) {
            throw new IllegalStateException("운영 회원 인증에는 SMTP 메일 설정이 필요합니다.");
        }
    }
}
