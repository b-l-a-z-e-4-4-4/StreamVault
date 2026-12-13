
package com.example.demo;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

@Service
public class EmailOtpService {

    private final JavaMailSender mailSender;
    private final String fromEmail;

    public EmailOtpService(
            JavaMailSender mailSender,
            @Value("${app.otp.email.from}") String fromEmail) {

        this.mailSender = mailSender;
        this.fromEmail = fromEmail;
    }

    public void sendOtp(String toEmail, String otp) {

        if (toEmail == null || toEmail.isBlank()
                || otp == null || otp.isBlank()) {
            throw new IllegalArgumentException(
                    "Recipient email and OTP are required");
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();

            MimeMessageHelper helper = new MimeMessageHelper(
                    message,
                    false,
                    StandardCharsets.UTF_8.name()
            );

            helper.setFrom(fromEmail, "StreamVault");
            helper.setTo(toEmail);
            helper.setSubject("Your StreamVault OTP");

            helper.setText(
                    "Your StreamVault OTP is: " + otp
                    + "\n\nDo not share this code with anyone."
                    + "\n\nIf you did not request this code, ignore this email."
            );

            mailSender.send(message);

        } catch (MessagingException e) {
            throw new IllegalStateException(
                    "Could not create StreamVault OTP email", e);
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(
                    "Invalid sender email encoding", e);
        }
    }
}
