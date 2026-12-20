package com.planly.notifier.application.dto;

import com.planly.notifier.domain.enums.NotificationStatus;
import java.time.LocalDate;

public record NotificationExecutionResult(
        LocalDate date,
        String recipient,
        NotificationStatus status,
        boolean deliveredNow,
        boolean skippedDuplicate,
        boolean skippedActiveLock,
        boolean dryRun,
        int attemptCount,
        String subject,
        String message
) {}
