package com.planly.notifier.application.dto;

import com.planly.notifier.domain.enums.NotificationChannel;
import com.planly.notifier.domain.enums.NotificationStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record NotificationHistoryResponse(
        Long id,
        LocalDate notificationDate,
        String recipient,
        NotificationChannel channel,
        NotificationStatus status,
        String subject,
        Integer sprintNo,
        Integer planDayNo,
        int taskCount,
        int totalEstimatedMinutes,
        int attemptCount,
        Instant sentAt,
        String providerMessageId,
        String lastError,
        Instant createdAt,
        Instant updatedAt,
        List<AttemptResponse> attempts
) {
    public record AttemptResponse(
            int attemptNo,
            Instant startedAt,
            Instant finishedAt,
            boolean success,
            boolean transientError,
            String errorCode,
            String errorMessage
    ) {}
}
