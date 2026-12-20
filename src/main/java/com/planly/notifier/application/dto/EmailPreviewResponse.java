package com.planly.notifier.application.dto;

import java.time.LocalDate;

public record EmailPreviewResponse(
        LocalDate date,
        String timezone,
        boolean hasTasks,
        String subject,
        String quoteText,
        String quoteAuthor,
        int sprintNo,
        int planDayNo,
        int taskCount,
        int totalEstimatedMinutes,
        String plainTextBody,
        String htmlBody
) {}
