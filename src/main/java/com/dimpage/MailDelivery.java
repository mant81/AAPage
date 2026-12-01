package com.dimpage;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class MailDelivery {
    private final ObjectProvider<JavaMailSender> sender;
    private final String mode;
    private final String from;
    private final Path directory;

    public MailDelivery(ObjectProvider<JavaMailSender> sender,
            @Value("${dimpage.mail.mode:file}") String mode,
            @Value("${dimpage.mail.from:noreply@dimpage.local}") String from,
            @Value("${dimpage.mail.directory:./data/mail-outbox}") String directory) {
        this.sender = sender;
        this.mode = mode;
        this.from = from;
        this.directory = Path.of(directory);
    }

    public void send(String email, String subject, String body) {
        if ("smtp".equals(mode)) {
            var mail = new SimpleMailMessage();
            mail.setFrom(from);
            mail.setTo(email);
            mail.setSubject(subject);
            mail.setText(body);
            sender.getObject().send(mail);
            return;
        }
        if (!"file".equals(mode)) throw new IllegalStateException("Unsupported mail mode");
        try {
            Files.createDirectories(directory);
            Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"));
            Path message = Files.createFile(directory.resolve(UUID.randomUUID() + ".eml"),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
            Files.writeString(message, "To: " + email + "\nSubject: " + subject + "\n\n" + body);
        } catch (IOException exception) {
            throw new IllegalStateException("메일을 준비하지 못했습니다.");
        }
    }
}
