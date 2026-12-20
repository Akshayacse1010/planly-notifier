package com.planly.notifier.domain.port;

import com.planly.notifier.domain.enums.NotificationChannel;

/**
 * Strategy interface for notification delivery channels (EMAIL today, WHATSAPP in future).
 */
public interface NotificationSender {

    NotificationChannel channel();

    DeliveryReceipt send(NotificationMessage message);

    record NotificationMessage(
            String recipient,
            String subject,
            String htmlBody,
            String plainTextBody,
            String correlationId
    ) {}

    record DeliveryReceipt(
            String providerMessageId
    ) {}
}
