package com.planly.notifier.infrastructure.notification;

import com.planly.notifier.domain.enums.NotificationChannel;
import com.planly.notifier.domain.exception.NotificationDeliveryException;
import com.planly.notifier.domain.port.NotificationSender;
import com.planly.notifier.infrastructure.config.AppProperties;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Gmail SMTP implementation of {@link NotificationSender} for the EMAIL channel.
 * Classifies SMTP failures into transient (retryable) vs permanent (non-retryable).
 */
@Component
public class GmailSmtpEmailSender implements NotificationSender {

    private static final Logger log = LoggerFactory.getLogger(GmailSmtpEmailSender.class);

    private final JavaMailSender mailSender;
    private final AppProperties properties;

    public GmailSmtpEmailSender(JavaMailSender mailSender, AppProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public DeliveryReceipt send(NotificationMessage message) {
        String fromAddress = properties.notification().fromAddress();
        if (fromAddress == null || fromAddress.isBlank()) {
            throw new NotificationDeliveryException(
                    "MAIL_USERNAME / MAIL_FROM is not configured; cannot send email",
                    false,
                    "CONFIG_MISSING_SENDER"
            );
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage,
                    true,
                    StandardCharsets.UTF_8.name()
            );
            helper.setFrom(new InternetAddress(fromAddress, properties.notification().fromName()));
            helper.setTo(message.recipient());
            helper.setSubject(message.subject());
            helper.setText(message.plainTextBody(), message.htmlBody());
            if (message.correlationId() != null && !message.correlationId().isBlank()) {
                mimeMessage.setHeader("X-Planly-Correlation-Id", message.correlationId());
            }

            mailSender.send(mimeMessage);
            String messageId = mimeMessage.getMessageID();
            log.info("SMTP provider accepted email recipient={} subject=\"{}\" messageId={} correlationId={}",
                    message.recipient(), message.subject(), messageId, message.correlationId());
            return new DeliveryReceipt(messageId);

        } catch (MailAuthenticationException ex) {
            throw new NotificationDeliveryException(
                    "SMTP authentication failed (verify MAIL_USERNAME and Gmail App Password)",
                    false,
                    "SMTP_AUTH_FAILED",
                    ex
            );
        } catch (MailSendException ex) {
            boolean transientErr = isTransientSendFailure(ex);
            throw new NotificationDeliveryException(
                    "SMTP send failed: " + safeMessage(ex),
                    transientErr,
                    transientErr ? "SMTP_TRANSIENT_ERROR" : "SMTP_SEND_REJECTED",
                    ex
            );
        } catch (MailException ex) {
            throw new NotificationDeliveryException(
                    "Mail provider error: " + safeMessage(ex),
                    true,
                    "SMTP_PROVIDER_ERROR",
                    ex
            );
        } catch (MessagingException | UnsupportedEncodingException ex) {
            throw new NotificationDeliveryException(
                    "Failed to compose MIME email: " + safeMessage(ex),
                    false,
                    "MIME_COMPOSE_ERROR",
                    ex
            );
        }
    }

    private boolean isTransientSendFailure(MailSendException ex) {
        String msg = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase();
        if (ex.getCause() instanceof AuthenticationFailedException) {
            return false;
        }
        // SMTP 5xx permanent recipient/syntax rejections should not be retried blindly.
        if (msg.contains("550 ") || msg.contains("553 ") || msg.contains("554 ") || msg.contains("535 ")) {
            return false;
        }
        // Connection resets, timeouts, 4xx temporary deferrals are transient.
        return true;
    }

    private String safeMessage(Throwable ex) {
        String raw = ex.getMessage();
        if (raw == null || raw.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        return raw.length() > 500 ? raw.substring(0, 500) : raw;
    }
}
