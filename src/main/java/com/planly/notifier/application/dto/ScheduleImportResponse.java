package com.planly.notifier.application.dto;

import com.planly.notifier.domain.enums.ScheduleSourceType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ScheduleImportResponse(
        Long scheduleId,
        ScheduleSourceType sourceType,
        String slug,
        String displayName,
        LocalDate startDate,
        LocalDate completionDate,
        int sprintsUpserted,
        int daysUpserted,
        int tasksCreated,
        int tasksUpdated,
        int linksResolved,
        int totalEstimatedMinutes,
        Instant importedAt,
        List<String> warnings
) {}
