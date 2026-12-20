package com.planly.notifier.domain.port;

import com.planly.notifier.domain.enums.ScheduleSourceType;
import java.time.LocalDate;
import java.util.List;

/**
 * Strategy interface for parsing study schedules from external formats (Planly JSON today, extensible later).
 */
public interface ScheduleParser {

    ScheduleSourceType sourceType();

    ParsedSchedule parse(String rawPayload);

    record ParsedSchedule(
            ScheduleSourceType sourceType,
            String externalSlug,
            String displayName,
            String status,
            LocalDate startDate,
            LocalDate initialCompletionDate,
            LocalDate currentCompletionDate,
            int totalEstMinutes,
            List<ParsedSprint> sprints,
            List<String> warnings
    ) {
        public int totalDays() {
            return sprints.stream().mapToInt(s -> s.days().size()).sum();
        }

        public int totalTasks() {
            return sprints.stream()
                    .flatMap(s -> s.days().stream())
                    .mapToInt(d -> d.tasks().size())
                    .sum();
        }
    }

    record ParsedSprint(
            long externalSprintId,
            int sprintNo,
            String status,
            LocalDate plannedStartDate,
            LocalDate plannedEndDate,
            Integer initialDaysAssigned,
            Integer actualDaysTaken,
            int totalEstMinutes,
            List<ParsedDay> days
    ) {}

    record ParsedDay(
            long externalDayId,
            int planDayNo,
            int sprintDayNo,
            LocalDate calendarDate,
            String sourceStatus,
            boolean catchUpDay,
            int estMinutes,
            List<ParsedTask> tasks
    ) {}

    record ParsedTask(
            long externalTaskId,
            Long contentId,
            String title,
            String contentSlug,
            String contentType,
            String routeSubject,
            String subjectSlug,
            int estMinutes,
            String sourceStatus,
            int sourceActualMinutes,
            boolean revision,
            boolean carriedForward,
            boolean backlog,
            int sortOrder
    ) {}
}
