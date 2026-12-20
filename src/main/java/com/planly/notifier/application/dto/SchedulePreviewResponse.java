package com.planly.notifier.application.dto;

import com.planly.notifier.domain.enums.ScheduleSourceType;
import java.time.LocalDate;
import java.util.List;

public record SchedulePreviewResponse(
        ScheduleSourceType sourceType,
        String slug,
        String displayName,
        String status,
        LocalDate startDate,
        LocalDate completionDate,
        int sprintCount,
        int dayCount,
        int taskCount,
        int totalEstimatedMinutes,
        int tasksWithVerifiedLinks,
        int tasksUnlinked,
        List<String> warnings
) {}
