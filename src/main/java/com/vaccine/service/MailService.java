package com.vaccine.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class MailService {

    private final JavaMailSender mailSender;
    private final String from;

    public MailService(JavaMailSender mailSender, @Value("${app.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Async
    public void sendResetEmail(String to, String name, String link, long expiryMinutes) {
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(from);
            msg.setTo(to);
            msg.setSubject("Reset your Vaccination Portal password");
            msg.setText("Hello " + name + ",\n\n"
                    + "We received a request to reset your password. Open this link to choose a new one:\n\n"
                    + link + "\n\n"
                    + "The link works once and expires in " + expiryMinutes + " minutes.\n"
                    + "If you did not ask for this, you can ignore this email. Your password stays the same.");
            mailSender.send(msg);
        } catch (Exception e) {
            log.error("Could not send reset email", e);   // logged, never shown to the caller
        }
    }
}