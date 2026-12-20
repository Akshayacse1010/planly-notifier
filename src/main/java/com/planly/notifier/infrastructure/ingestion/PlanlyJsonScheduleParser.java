package com.planly.notifier.infrastructure.ingestion;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.planly.notifier.domain.enums.ScheduleSourceType;
import com.planly.notifier.domain.exception.ScheduleValidationException;
import com.planly.notifier.domain.port.ScheduleParser;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.stereotype.Component;

/**
 * Strict, validating parser for TUF+ Planly exported JSON schedules.
 * Reads sprint/day/task hierarchy from the {@code roadmap} array and cross-checks metadata against {@code header}.
 */
@Component
public class PlanlyJsonScheduleParser implements ScheduleParser {

    private final ObjectMapper objectMapper;

    public PlanlyJsonScheduleParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public ScheduleSourceType sourceType() {
        return ScheduleSourceType.PLANLY;
    }

    @Override
    public ParsedSchedule parse(String rawPayload) {
        if (rawPayload == null || rawPayload.isBlank()) {
            throw new ScheduleValidationException("Planly JSON payload must not be blank");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(rawPayload);
        } catch (JsonProcessingException ex) {
            throw new ScheduleValidationException("Malformed Planly JSON: " + ex.getOriginalMessage(), ex);
        }

        if (root == null || !root.isObject()) {
            throw new ScheduleValidationException("Planly JSON root must be a JSON object");
        }

        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        String slug = requiredText(root, "slug", "slug", errors);
        String status = optionalText(root, "status", "active");

        JsonNode header = root.get("header");
        String displayName = header != null && header.isObject()
                ? optionalText(header, "display_name", slug != null ? slug : "Planly DSA Schedule")
                : (slug != null ? slug : "Planly DSA Schedule");
        LocalDate headerStartDate = header != null && header.isObject()
                ? optionalDate(header, "start_date", "header.start_date", errors)
                : null;
        LocalDate initialCompletion = header != null && header.isObject()
                ? optionalDate(header, "initial_completion_date", "header.initial_completion_date", errors)
                : null;
        LocalDate currentCompletion = header != null && header.isObject()
                ? optionalDate(header, "current_completion_date", "header.current_completion_date", errors)
                : null;
        Integer headerTotalMinutes = header != null && header.isObject()
                ? optionalNonNegativeInt(header, "total_est_minutes", "header.total_est_minutes", errors)
                : null;

        JsonNode roadmap = root.get("roadmap");
        if (roadmap == null || !roadmap.isArray() || roadmap.isEmpty()) {
            errors.add("roadmap must be a non-empty array of sprints");
            throw new ScheduleValidationException("Invalid Planly schedule JSON", errors);
        }

        Set<Long> seenSprintIds = new HashSet<>();
        Set<Integer> seenSprintNos = new HashSet<>();
        Set<Long> seenDayIds = new HashSet<>();
        Set<LocalDate> seenDates = new HashSet<>();
        Set<Long> seenTaskIds = new HashSet<>();

        List<ParsedSprint> parsedSprints = new ArrayList<>();
        int computedTotalMinutes = 0;
        LocalDate earliestDate = null;

        for (int si = 0; si < roadmap.size(); si++) {
            JsonNode sprintNode = roadmap.get(si);
            String spPath = "roadmap[" + si + "]";
            if (!sprintNode.isObject()) {
                errors.add(spPath + " must be an object");
                continue;
            }

            Long sprintId = requiredLong(sprintNode, "sprint_id", spPath + ".sprint_id", errors);
            Integer sprintNo = requiredPositiveInt(sprintNode, "sprint_no", spPath + ".sprint_no", errors);
            String sprintStatus = optionalText(sprintNode, "status", "upcoming");
            LocalDate plannedStart = requiredDate(sprintNode, "planned_start_date", spPath + ".planned_start_date", errors);
            LocalDate plannedEnd = requiredDate(sprintNode, "planned_end_date", spPath + ".planned_end_date", errors);
            Integer initialDays = optionalNonNegativeInt(sprintNode, "initial_days_assigned", spPath + ".initial_days_assigned", errors);
            Integer actualDays = optionalNonNegativeInt(sprintNode, "actual_days_taken", spPath + ".actual_days_taken", errors);
            Integer declaredSprintEst = optionalNonNegativeInt(sprintNode, "total_est_minutes", spPath + ".total_est_minutes", errors);

            if (sprintId != null && !seenSprintIds.add(sprintId)) {
                errors.add("Duplicate sprint_id detected: " + sprintId);
            }
            if (sprintNo != null && !seenSprintNos.add(sprintNo)) {
                errors.add("Duplicate sprint_no detected: " + sprintNo);
            }
            if (plannedStart != null && plannedEnd != null && plannedEnd.isBefore(plannedStart)) {
                errors.add(spPath + " planned_end_date (" + plannedEnd + ") is before planned_start_date (" + plannedStart + ")");
            }

            JsonNode daysNode = sprintNode.get("days");
            if (daysNode == null || !daysNode.isArray()) {
                errors.add(spPath + ".days must be an array");
                continue;
            }

            List<ParsedDay> parsedDays = new ArrayList<>();
            int computedSprintMinutes = 0;

            for (int di = 0; di < daysNode.size(); di++) {
                JsonNode dayNode = daysNode.get(di);
                String dayPath = spPath + ".days[" + di + "]";
                if (!dayNode.isObject()) {
                    errors.add(dayPath + " must be an object");
                    continue;
                }

                Long dayId = requiredLong(dayNode, "day_id", dayPath + ".day_id", errors);
                Integer planDayNo = requiredPositiveInt(dayNode, "plan_day_no", dayPath + ".plan_day_no", errors);
                Integer sprintDayNo = requiredPositiveInt(dayNode, "sprint_day_no", dayPath + ".sprint_day_no", errors);
                LocalDate calendarDate = requiredDate(dayNode, "calendar_date", dayPath + ".calendar_date", errors);
                String dayStatus = optionalText(dayNode, "status", "not_started");
                boolean catchUpDay = dayNode.path("is_catch_up_day").asBoolean(false);
                Integer declaredDayEst = optionalNonNegativeInt(dayNode, "est_minutes", dayPath + ".est_minutes", errors);

                if (dayId != null && !seenDayIds.add(dayId)) {
                    errors.add("Duplicate day_id detected: " + dayId);
                }
                if (calendarDate != null && !seenDates.add(calendarDate)) {
                    errors.add("Duplicate calendar_date detected: " + calendarDate);
                }
                if (calendarDate != null && (earliestDate == null || calendarDate.isBefore(earliestDate))) {
                    earliestDate = calendarDate;
                }

                JsonNode tasksNode = dayNode.get("tasks");
                if (tasksNode == null || !tasksNode.isArray()) {
                    errors.add(dayPath + ".tasks must be an array");
                    continue;
                }

                List<ParsedTask> parsedTasks = new ArrayList<>();
                int computedDayMinutes = 0;

                for (int ti = 0; ti < tasksNode.size(); ti++) {
                    JsonNode taskNode = tasksNode.get(ti);
                    String taskPath = dayPath + ".tasks[" + ti + "]";
                    if (!taskNode.isObject()) {
                        errors.add(taskPath + " must be an object");
                        continue;
                    }

                    Long taskId = requiredLong(taskNode, "task_id", taskPath + ".task_id", errors);
                    Long contentId = optionalLong(taskNode, "content_id");
                    String rawTitle = requiredText(taskNode, "content_name", taskPath + ".content_name", errors);
                    String contentSlug = optionalText(taskNode, "content_slug", optionalText(taskNode, "slug", null));
                    String contentType = optionalText(taskNode, "content_type", "Practice");
                    String routeSubject = optionalText(taskNode, "route_subject", "dsa");
                    String subjectSlug = optionalText(taskNode, "subject_slug", null);
                    Integer estMinutes = optionalNonNegativeInt(taskNode, "est_minutes", taskPath + ".est_minutes", errors);
                    String taskStatus = optionalText(taskNode, "status", "not_started");
                    int actualMinutes = taskNode.path("actual_minutes").asInt(0);
                    boolean revision = taskNode.path("is_revision").asBoolean(false);
                    boolean carriedForward = taskNode.path("is_carried_forward").asBoolean(false);
                    boolean backlog = taskNode.path("is_backlog").asBoolean(false);

                    if (taskId != null && !seenTaskIds.add(taskId)) {
                        errors.add("Duplicate task_id detected: " + taskId);
                    }

                    if (taskId != null && rawTitle != null) {
                        int safeEst = estMinutes != null ? estMinutes : 0;
                        computedDayMinutes += safeEst;
                        // Trim incidental leading/trailing spaces present in some Planly titles,
                        // while preserving content_slug verbatim (some TUF slugs end with '-').
                        parsedTasks.add(new ParsedTask(
                                taskId,
                                contentId,
                                rawTitle.trim(),
                                contentSlug == null ? null : contentSlug.trim(),
                                contentType,
                                routeSubject,
                                subjectSlug,
                                safeEst,
                                taskStatus,
                                Math.max(0, actualMinutes),
                                revision,
                                carriedForward,
                                backlog,
                                ti
                        ));
                    }
                }

                if (declaredDayEst != null && declaredDayEst != computedDayMinutes) {
                    warnings.add("Day " + calendarDate + " declared est_minutes=" + declaredDayEst
                            + " but task sum=" + computedDayMinutes + "; using task sum");
                }

                if (dayId != null && planDayNo != null && sprintDayNo != null && calendarDate != null) {
                    computedSprintMinutes += computedDayMinutes;
                    parsedDays.add(new ParsedDay(
                            dayId,
                            planDayNo,
                            sprintDayNo,
                            calendarDate,
                            dayStatus,
                            catchUpDay,
                            computedDayMinutes,
                            List.copyOf(parsedTasks)
                    ));
                }
            }

            if (declaredSprintEst != null && declaredSprintEst != computedSprintMinutes) {
                warnings.add("Sprint " + sprintNo + " declared total_est_minutes=" + declaredSprintEst
                        + " but day sum=" + computedSprintMinutes + "; using computed sum");
            }

            if (sprintId != null && sprintNo != null && plannedStart != null && plannedEnd != null) {
                computedTotalMinutes += computedSprintMinutes;
                parsedSprints.add(new ParsedSprint(
                        sprintId,
                        sprintNo,
                        sprintStatus,
                        plannedStart,
                        plannedEnd,
                        initialDays,
                        actualDays,
                        computedSprintMinutes,
                        List.copyOf(parsedDays)
                ));
            }
        }

        if (headerTotalMinutes != null && headerTotalMinutes != computedTotalMinutes) {
            warnings.add("Header declared total_est_minutes=" + headerTotalMinutes
                    + " but computed total=" + computedTotalMinutes + "; using computed total");
        }

        if (!errors.isEmpty()) {
            throw new ScheduleValidationException("Planly schedule JSON failed validation with " + errors.size() + " error(s)", errors);
        }

        LocalDate resolvedStartDate = headerStartDate != null ? headerStartDate : earliestDate;
        if (resolvedStartDate == null) {
            throw new ScheduleValidationException("Could not determine schedule start_date from header or roadmap days");
        }

        return new ParsedSchedule(
                ScheduleSourceType.PLANLY,
                slug.trim(),
                displayName.trim(),
                status,
                resolvedStartDate,
                initialCompletion,
                currentCompletion,
                computedTotalMinutes,
                List.copyOf(parsedSprints),
                List.copyOf(warnings)
        );
    }

    private String requiredText(JsonNode node, String field, String path, List<String> errors) {
        JsonNode val = node.get(field);
        if (val == null || val.isNull() || !val.isTextual() || val.asText().trim().isEmpty()) {
            errors.add(path + " is required and must be a non-empty string");
            return null;
        }
        return val.asText();
    }

    private String optionalText(JsonNode node, String field, String defaultValue) {
        JsonNode val = node.get(field);
        if (val == null || val.isNull() || !val.isTextual() || val.asText().trim().isEmpty()) {
            return defaultValue;
        }
        return val.asText().trim();
    }

    private Long requiredLong(JsonNode node, String field, String path, List<String> errors) {
        JsonNode val = node.get(field);
        if (val == null || val.isNull() || !val.canConvertToLong()) {
            errors.add(path + " is required and must be an integer");
            return null;
        }
        return val.asLong();
    }

    private Long optionalLong(JsonNode node, String field) {
        JsonNode val = node.get(field);
        if (val == null || val.isNull() || !val.canConvertToLong()) {
            return null;
        }
        return val.asLong();
    }

    private Integer requiredPositiveInt(JsonNode node, String field, String path, List<String> errors) {
        JsonNode val = node.get(field);
        if (val == null || val.isNull() || !val.isIntegralNumber() || val.asInt() <= 0) {
            errors.add(path + " is required and must be a positive integer");
            return null;
        }
        return val.asInt();
    }

    private Integer optionalNonNegativeInt(JsonNode node, String field, String path, List<String> errors) {
        JsonNode val = node.get(field);
        if (val == null || val.isNull()) {
            return null;
        }
        if (!val.isIntegralNumber() || val.asInt() < 0) {
            errors.add(path + " must be a non-negative integer");
            return null;
        }
        return val.asInt();
    }

    private LocalDate requiredDate(JsonNode node, String field, String path, List<String> errors) {
        LocalDate parsed = optionalDate(node, field, path, errors);
        if (parsed == null) {
            errors.add(path + " is required and must be an ISO-8601 date (YYYY-MM-DD)");
        }
        return parsed;
    }

    private LocalDate optionalDate(JsonNode node, String field, String path, List<String> errors) {
        JsonNode val = node.get(field);
        if (val == null || val.isNull()) {
            return null;
        }
        if (!val.isTextual()) {
            errors.add(path + " must be an ISO-8601 date string (YYYY-MM-DD)");
            return null;
        }
        try {
            return LocalDate.parse(val.asText().trim());
        } catch (DateTimeParseException ex) {
            errors.add(path + " has invalid date format: " + val.asText());
            return null;
        }
    }
}
