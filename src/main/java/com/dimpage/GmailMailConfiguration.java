package com.dimpage;

import java.net.URI;
import java.util.Properties;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSenderImpl;

@Configuration
@Profile("gmail")
public class GmailMailConfiguration {
    @Bean
    public JavaMailSenderImpl gmailMailSender(Environment environment) {
        String account = environment.getRequiredProperty("SMTP_USERNAME").trim();
        String password = environment.getRequiredProperty("SMTP_PASSWORD").replaceAll("\\s", "");
        if (!account.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$") || password.isBlank()) {
            throw new IllegalStateException("Gmail 발신 계정과 Google 앱 비밀번호 설정을 확인하세요.");
        }
        var sender = new JavaMailSenderImpl();
        sender.setHost("smtp.gmail.com");
        sender.setPort(587);
        sender.setProtocol("smtp");
        sender.setUsername(account);
        sender.setPassword(password);
        sender.setDefaultEncoding("UTF-8");
        Properties properties = sender.getJavaMailProperties();
        properties.setProperty("mail.smtp.auth", "true");
        properties.setProperty("mail.smtp.auth.mechanisms", "LOGIN");
        properties.setProperty("mail.smtp.starttls.enable", "true");
        properties.setProperty("mail.smtp.starttls.required", "true");
        properties.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        properties.setProperty("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        properties.setProperty("mail.smtp.connectiontimeout", "5000");
        properties.setProperty("mail.smtp.timeout", "10000");
        properties.setProperty("mail.smtp.writetimeout", "10000");
        properties.setProperty("mail.debug", "false");
        String proxy = environment.getProperty("SMTP_HTTP_PROXY",
            environment.getProperty("HTTPS_PROXY", ""));
        if (!proxy.isBlank()) {
            URI uri;
            try { uri = URI.create(proxy); }
            catch (IllegalArgumentException exception) {
                throw new IllegalStateException("SMTP_HTTP_PROXY 주소 형식을 확인하세요.");
            }
            if (!"http".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getPort() < 1) {
                throw new IllegalStateException("SMTP_HTTP_PROXY는 HTTP CONNECT 프록시 주소여야 합니다.");
            }
            properties.setProperty("mail.smtp.proxy.host", uri.getHost());
            properties.setProperty("mail.smtp.proxy.port", Integer.toString(uri.getPort()));
        }
        return sender;
    }
}
