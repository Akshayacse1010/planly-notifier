package com.planly.notifier.application.service;

import com.planly.notifier.domain.enums.NotificationChannel;
import com.planly.notifier.domain.exception.DomainException;
import com.planly.notifier.domain.port.NotificationSender;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class NotificationChannelRegistry {

    private final Map<NotificationChannel, NotificationSender> senders;

    public NotificationChannelRegistry(List<NotificationSender> senderList) {
        Map<NotificationChannel, NotificationSender> map = new EnumMap<>(NotificationChannel.class);
        for (NotificationSender sender : senderList) {
            map.put(sender.channel(), sender);
        }
        this.senders = Map.copyOf(map);
    }

    public NotificationSender getSender(NotificationChannel channel) {
        NotificationSender sender = senders.get(channel);
        if (sender == null) {
            throw new DomainException("No notification sender registered for channel: " + channel);
        }
        return sender;
    }
}
