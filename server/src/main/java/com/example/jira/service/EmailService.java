
package com.example.jira.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import jakarta.annotation.PostConstruct;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Value("${SMTP_USERNAME:}")
    private String smtpUsername;

    @Value("${SMTP_PASSWORD:}")
    private String smtpPassword;

    @Autowired
    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @PostConstruct
    public void configureMailSender() {
        if (mailSender instanceof JavaMailSenderImpl) {
            JavaMailSenderImpl impl = (JavaMailSenderImpl) mailSender;
            impl.setUsername(smtpUsername);
            impl.setPassword(smtpPassword);
            logger.info("SMTP credentials configured on JavaMailSender.");
        }
    }

    public boolean sendEmail(String to, String subject, String htmlBody) {

        if (smtpUsername == null || smtpUsername.isBlank()
                || smtpPassword == null || smtpPassword.isBlank()) {
            logger.warn("Skipping email to {} because SMTP credentials are not configured", to);
            return false;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true);

            helper.setFrom(smtpUsername);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);

            mailSender.send(message);

            logger.info("Email sent to {} with subject '{}'", to, subject);
            return true;

        } catch (MailException | MessagingException e) {
            logger.warn("Failed to send email to {}: {}", to, e.getMessage());
            return false;
        }
    }
}
