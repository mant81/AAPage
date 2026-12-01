package com.dimpage;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties={
    "spring.datasource.url=jdbc:h2:mem:gmail-profile;MODE=MariaDB;DB_CLOSE_DELAY=-1",
    "SMTP_USERNAME=fixture@example.test",
    "SMTP_PASSWORD=abcdefghijklmnop",
    "DIMPAGE_MAIL_FROM=fixture@example.test"
})
@ActiveProfiles("gmail")
class GmailProfileTest {
    @Autowired JavaMailSenderImpl sender;
    @Autowired Environment environment;

    @Test
    void gmailProfileWiresSenderFromAddressAndSmtpModeWithoutSending() {
        assertEquals("smtp.gmail.com",sender.getHost());
        assertEquals(587,sender.getPort());
        assertEquals("fixture@example.test",environment.getProperty("dimpage.mail.from"));
        assertEquals("smtp",environment.getProperty("dimpage.mail.mode"));
        assertEquals("true",sender.getJavaMailProperties().getProperty("mail.smtp.starttls.required"));
    }
}
