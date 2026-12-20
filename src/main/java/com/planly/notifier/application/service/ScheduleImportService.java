package com.planly.notifier.application.service;

import com.planly.notifier.application.dto.ScheduleImportResponse;
import com.planly.notifier.application.dto.SchedulePreviewResponse;
import com.planly.notifier.domain.enums.ScheduleSourceType;
import com.planly.notifier.domain.model.PlanDay;
import com.planly.notifier.domain.model.Sprint;
import com.planly.notifier.domain.model.StudySchedule;
import com.planly.notifier.domain.model.StudyTask;
import com.planly.notifier.domain.port.ProblemResourceResolver;
import com.planly.notifier.domain.port.ScheduleParser;
import com.planly.notifier.domain.port.ScheduleParser.ParsedDay;
import com.planly.notifier.domain.port.ScheduleParser.ParsedSchedule;
import com.planly.notifier.domain.port.ScheduleParser.ParsedSprint;
import com.planly.notifier.domain.port.ScheduleParser.ParsedTask;
import com.planly.notifier.domain.port.TimeProvider;
import com.planly.notifier.infrastructure.persistence.PlanDayRepository;
import com.planly.notifier.infrastructure.persistence.SprintRepository;
import com.planly.notifier.infrastructure.persistence.StudyScheduleRepository;
import com.planly.notifier.infrastructure.persistence.StudyTaskRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles validating, previewing, and transactionally importing schedules idempotently.
 * Preserves application-side task completion state and already-resolved problem links across re-imports.
 */
@Service
public class ScheduleImportService {

    private static final Logger log = LoggerFactory.getLogger(ScheduleImportService.class);

    private final ScheduleParserRegistry parserRegistry;
    private final ProblemResourceResolver resourceResolver;
    private final StudyScheduleRepository scheduleRepository;
    private final SprintRepository sprintRepository;
    private final PlanDayRepository planDayRepository;
    private final StudyTaskRepository taskRepository;
    private final TimeProvider timeProvider;

    public ScheduleImportService(ScheduleParserRegistry parserRegistry,
                                 ProblemResourceResolver resourceResolver,
                                 StudyScheduleRepository scheduleRepository,
                                 SprintRepository sprintRepository,
                                 PlanDayRepository planDayRepository,
                                 StudyTaskRepository taskRepository,
                                 TimeProvider timeProvider) {
        this.parserRegistry = parserRegistry;
        this.resourceResolver = resourceResolver;
        this.scheduleRepository = scheduleRepository;
        this.sprintRepository = sprintRepository;
        this.planDayRepository = planDayRepository;
        this.taskRepository = taskRepository;
        this.timeProvider = timeProvider;
    }

    @Transactional(readOnly = true)
    public SchedulePreviewResponse preview(ScheduleSourceType sourceType, String rawPayload) {
        ScheduleParser parser = parserRegistry.getParser(sourceType);
        ParsedSchedule parsed = parser.parse(rawPayload);

        int linkedCount = 0;
        for (ParsedSprint sprint : parsed.sprints()) {
            for (ParsedDay day : sprint.days()) {
                for (ParsedTask task : day.tasks()) {
                    if (resourceResolver.resolve(task.title(), task.contentSlug()).isPresent()) {
                        linkedCount++;
                    }
                }
            }
        }
        int totalTasks = parsed.totalTasks();
        return new SchedulePreviewResponse(
                parsed.sourceType(),
                parsed.externalSlug(),
                parsed.displayName(),
                parsed.status(),
                parsed.startDate(),
                parsed.currentCompletionDate(),
                parsed.sprints().size(),
                parsed.totalDays(),
                totalTasks,
                parsed.totalEstMinutes(),
                linkedCount,
                totalTasks - linkedCount,
                parsed.warnings()
        );
    }

    @Transactional
    public ScheduleImportResponse importSchedule(ScheduleSourceType sourceType, String rawPayload) {
        ScheduleParser parser = parserRegistry.getParser(sourceType);
        ParsedSchedule parsed = parser.parse(rawPayload);
        Instant now = timeProvider.now();

        StudySchedule schedule = scheduleRepository
                .findBySourceTypeAndExternalSlug(parsed.sourceType(), parsed.externalSlug())
                .map(existing -> {
                    existing.updateMetadata(
                            parsed.displayName(),
                            parsed.status(),
                            parsed.startDate(),
                            parsed.initialCompletionDate(),
                            parsed.currentCompletionDate(),
                            parsed.totalEstMinutes(),
                            now
                    );
                    return existing;
                })
                .orElseGet(() -> new StudySchedule(
                        parsed.sourceType(),
                        parsed.externalSlug(),
                        parsed.displayName(),
                        parsed.status(),
                        parsed.startDate(),
                        parsed.initialCompletionDate(),
                        parsed.currentCompletionDate(),
                        parsed.totalEstMinutes(),
                        now
                ));
        schedule = scheduleRepository.saveAndFlush(schedule);

        // Index existing entities for O(1) idempotent upsert lookups.
        Map<Long, Sprint> sprintsByExternalId = new HashMap<>();
        for (Sprint s : sprintRepository.findByScheduleIdOrderBySprintNoAsc(schedule.getId())) {
            sprintsByExternalId.put(s.getExternalSprintId(), s);
        }

        Map<Long, PlanDay> daysByExternalId = new HashMap<>();
        Map<LocalDate, PlanDay> daysByDate = new HashMap<>();
        for (PlanDay d : planDayRepository.findByScheduleId(schedule.getId())) {
            daysByExternalId.put(d.getExternalDayId(), d);
            daysByDate.put(d.getCalendarDate(), d);
        }

        Map<Long, StudyTask> tasksByExternalId = new HashMap<>();
        for (StudyTask t : taskRepository.findByScheduleId(schedule.getId())) {
            tasksByExternalId.put(t.getExternalTaskId(), t);
        }

        int sprintsUpserted = 0;
        int daysUpserted = 0;
        int tasksCreated = 0;
        int tasksUpdated = 0;
        int linksResolved = 0;

        for (ParsedSprint ps : parsed.sprints()) {
            Sprint sprint = sprintsByExternalId.get(ps.externalSprintId());
            if (sprint == null) {
                sprint = new Sprint(
                        schedule,
                        ps.externalSprintId(),
                        ps.sprintNo(),
                        ps.status(),
                        ps.plannedStartDate(),
                        ps.plannedEndDate(),
                        ps.initialDaysAssigned(),
                        ps.actualDaysTaken(),
                        ps.totalEstMinutes(),
                        now
                );
            } else {
                sprint.updateFromImport(
                        ps.sprintNo(),
                        ps.status(),
                        ps.plannedStartDate(),
                        ps.plannedEndDate(),
                        ps.initialDaysAssigned(),
                        ps.actualDaysTaken(),
                        ps.totalEstMinutes(),
                        now
                );
            }
            sprint = sprintRepository.save(sprint);
            sprintsByExternalId.put(ps.externalSprintId(), sprint);
            sprintsUpserted++;

            for (ParsedDay pd : ps.days()) {
                PlanDay day = daysByExternalId.get(pd.externalDayId());
                if (day == null) {
                    day = daysByDate.get(pd.calendarDate());
                }
                if (day == null) {
                    day = new PlanDay(
                            schedule,
                            sprint,
                            pd.externalDayId(),
                            pd.planDayNo(),
                            pd.sprintDayNo(),
                            pd.calendarDate(),
                            pd.sourceStatus(),
                            pd.catchUpDay(),
                            pd.estMinutes(),
                            pd.tasks().size(),
                            now
                    );
                } else {
                    day.updateFromImport(
                            sprint,
                            pd.planDayNo(),
                            pd.sprintDayNo(),
                            pd.calendarDate(),
                            pd.sourceStatus(),
                            pd.catchUpDay(),
                            pd.estMinutes(),
                            pd.tasks().size(),
                            now
                    );
                }
                day = planDayRepository.save(day);
                daysByExternalId.put(pd.externalDayId(), day);
                daysByDate.put(pd.calendarDate(), day);
                daysUpserted++;

                for (ParsedTask pt : pd.tasks()) {
                    StudyTask task = tasksByExternalId.get(pt.externalTaskId());
                    if (task == null) {
                        task = new StudyTask(
                                schedule,
                                day,
                                pt.externalTaskId(),
                                pt.contentId(),
                                pt.title(),
                                pt.contentSlug(),
                                pt.contentType(),
                                pt.routeSubject(),
                                pt.subjectSlug(),
                                pt.estMinutes(),
                                pt.sourceStatus(),
                                pt.sourceActualMinutes(),
                                pt.revision(),
                                pt.carriedForward(),
                                pt.backlog(),
                                pt.sortOrder(),
                                now
                        );
                        tasksCreated++;
                    } else {
                        // Preserves app_completion_status, app_completed_at, app_notes
                        task.updateFromImport(
                                day,
                                pt.contentId(),
                                pt.title(),
                                pt.contentSlug(),
                                pt.contentType(),
                                pt.routeSubject(),
                                pt.subjectSlug(),
                                pt.estMinutes(),
                                pt.sourceStatus(),
                                pt.sourceActualMinutes(),
                                pt.revision(),
                                pt.carriedForward(),
                                pt.backlog(),
                                pt.sortOrder(),
                                now
                        );
                        tasksUpdated++;
                    }

                    // Resolve verified link only if not already resolved, avoiding repeated lookups/overwrites.
                    if (!task.isLinkResolved()) {
                        Optional<ProblemResourceResolver.ResolvedProblemLink> resolved =
                                resourceResolver.resolve(task.getTitle(), task.getContentSlug());
                        if (resolved.isPresent()) {
                            ProblemResourceResolver.ResolvedProblemLink link = resolved.get();
                            task.applyResolvedLink(link.url(), link.source(), link.verifiedTitle(), now);
                            linksResolved++;
                        }
                    }

                    task = taskRepository.save(task);
                    tasksByExternalId.put(pt.externalTaskId(), task);
                }
            }
        }

        log.info("Imported schedule slug={} sprints={} days={} tasksCreated={} tasksUpdated={} linksResolved={} totalEstMinutes={}",
                schedule.getExternalSlug(), sprintsUpserted, daysUpserted, tasksCreated, tasksUpdated,
                linksResolved, schedule.getTotalEstMinutes());

        return new ScheduleImportResponse(
                schedule.getId(),
                schedule.getSourceType(),
                schedule.getExternalSlug(),
                schedule.getDisplayName(),
                schedule.getStartDate(),
                schedule.getCurrentCompletionDate(),
                sprintsUpserted,
                daysUpserted,
                tasksCreated,
                tasksUpdated,
                linksResolved,
                schedule.getTotalEstMinutes(),
                now,
                parsed.warnings()
        );
    }
}
