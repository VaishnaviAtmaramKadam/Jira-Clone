
package com.example.jira.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

@Service
public class EmailService {

    private static final Logger logger =
            LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Value("${SMTP_USERNAME:}")
    private String smtpUsername;

    @Value("${SMTP_PASSWORD:}")
    private String smtpPassword;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @PostConstruct
    public void configureMailSender() {

        boolean usernamePresent =
                smtpUsername != null && !smtpUsername.isBlank();

        boolean passwordPresent =
                smtpPassword != null && !smtpPassword.isBlank();

        logger.info("SMTP username present: {}", usernamePresent);
        logger.info("SMTP password present: {}", passwordPresent);

        if (mailSender instanceof JavaMailSenderImpl) {

            JavaMailSenderImpl impl =
                    (JavaMailSenderImpl) mailSender;

            if (usernamePresent && passwordPresent) {
                impl.setUsername(smtpUsername);
                impl.setPassword(smtpPassword);

                logger.info(
                        "SMTP credentials successfully configured on JavaMailSender."
                );
            } else {
                logger.warn(
                        "SMTP credentials are missing in EmailService."
                );
            }
        } else {
            logger.warn(
                    "JavaMailSender is not an instance of JavaMailSenderImpl."
            );
        }
    }

    public boolean sendEmail(
            String to,
            String subject,
            String htmlBody
    ) {

        if (smtpUsername == null || smtpUsername.isBlank()
                || smtpPassword == null || smtpPassword.isBlank()) {

            logger.warn(
                    "Skipping email to {} because SMTP credentials are not configured.",
                    to
            );

            return false;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();

            MimeMessageHelper helper =
                    new MimeMessageHelper(message, true);

            helper.setFrom(smtpUsername);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);

            mailSender.send(message);

            logger.info(
                    "Email sent successfully to {} with subject '{}'.",
                    to,
                    subject
            );

            return true;

        } catch (MailException | MessagingException e) {

            logger.error(
                    "Failed to send email to {}. Error: {}",
                    to,
                    e.getMessage()
            );

            return false;
        }
    }
}
