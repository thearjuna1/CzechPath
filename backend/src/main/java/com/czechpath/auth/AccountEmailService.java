package com.czechpath.auth;

import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
public class AccountEmailService {
    private final JavaMailSender mailSender;
    private final String appBaseUrl;
    private final String from;

    public AccountEmailService(JavaMailSender mailSender,
                               @Value("${czechpath.app-base-url}") String appBaseUrl,
                               @Value("${czechpath.mail-from:no-reply@czechpath.local}") String from) {
        this.mailSender = mailSender;
        this.appBaseUrl = appBaseUrl.replaceAll("/+$", "");
        this.from = from;
    }

    public void sendVerification(String email, String token) {
        send(email, "Verify your CzechPath email",
                "Welcome to CzechPath!\n\nVerify your email using this link:\n"
                        + appBaseUrl + "/verify-email?token=" + encode(token)
                        + "\n\nThis link expires in 24 hours.");
    }

    public void sendPasswordReset(String email, String token) {
        send(email, "Reset your CzechPath password",
                "A password reset was requested for your CzechPath account.\n\n"
                        + "Choose a new password using this link:\n"
                        + appBaseUrl + "/reset-password?token=" + encode(token)
                        + "\n\nThis link expires in 30 minutes. If you did not request this, ignore this email.");
    }

    private void send(String email, String subject, String body) {
        try {
            var message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(email);
            helper.setSubject(subject);
            helper.setText(body, false);
            mailSender.send(message);
        } catch (jakarta.mail.MessagingException exception) {
            throw new MailPreparationException("Could not prepare CzechPath account email.", exception);
        }
    }

    private static String encode(String token) {
        return java.net.URLEncoder.encode(token, StandardCharsets.UTF_8);
    }
}
