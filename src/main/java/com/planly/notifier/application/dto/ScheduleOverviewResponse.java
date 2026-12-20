package com.planly.notifier.application.dto;

import com.planly.notifier.domain.enums.ScheduleSourceType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ScheduleOverviewResponse(
        Long id,
        ScheduleSourceType sourceType,
        String slug,
        String displayName,
        String status,
        LocalDate startDate,
        LocalDate initialCompletionDate,
        LocalDate currentCompletionDate,
        int totalSprints,
        int totalDays,
        int totalTasks,
        int completedTasks,
        int resolvedLinks,
        int totalEstimatedMinutes,
        Instant lastImportedAt,
        List<SprintSummaryResponse> sprints
) {
    public record SprintSummaryResponse(
            int sprintNo,
            String status,
            LocalDate plannedStartDate,
            LocalDate plannedEndDate,
            int dayCount,
            int taskCount,
            int completedTaskCount,
            int totalEstimatedMinutes
    ) {}
}
