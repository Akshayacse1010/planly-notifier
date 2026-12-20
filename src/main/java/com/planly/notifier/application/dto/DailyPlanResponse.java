package com.planly.notifier.application.dto;

import java.time.LocalDate;
import java.util.List;

public record DailyPlanResponse(
        LocalDate date,
        String timezone,
        String scheduleSlug,
        String scheduleName,
        int sprintNo,
        int planDayNo,
        int sprintDayNo,
        boolean catchUpDay,
        int totalTasks,
        int completedTasks,
        int totalEstimatedMinutes,
        List<TaskResponse> tasks
) {}
