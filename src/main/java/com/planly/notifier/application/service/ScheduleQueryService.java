package com.planly.notifier.application.service;

import com.planly.notifier.application.dto.*;
import com.planly.notifier.domain.enums.TaskCompletionStatus;
import com.planly.notifier.domain.exception.ResourceNotFoundException;
import com.planly.notifier.domain.model.PlanDay;
import com.planly.notifier.domain.model.Sprint;
import com.planly.notifier.domain.model.StudySchedule;
import com.planly.notifier.domain.model.StudyTask;
import com.planly.notifier.domain.port.TimeProvider;
import com.planly.notifier.infrastructure.config.AppProperties;
import com.planly.notifier.infrastructure.persistence.PlanDayRepository;
import com.planly.notifier.infrastructure.persistence.SprintRepository;
import com.planly.notifier.infrastructure.persistence.StudyScheduleRepository;
import com.planly.notifier.infrastructure.persistence.StudyTaskRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduleQueryService {

    private final StudyScheduleRepository scheduleRepository;
    private final SprintRepository sprintRepository;
    private final PlanDayRepository planDayRepository;
    private final StudyTaskRepository taskRepository;
    private final TimeProvider timeProvider;
    private final AppProperties properties;

    public ScheduleQueryService(StudyScheduleRepository scheduleRepository,
                                SprintRepository sprintRepository,
                                PlanDayRepository planDayRepository,
                                StudyTaskRepository taskRepository,
                                TimeProvider timeProvider,
                                AppProperties properties) {
        this.scheduleRepository = scheduleRepository;
        this.sprintRepository = sprintRepository;
        this.planDayRepository = planDayRepository;
        this.taskRepository = taskRepository;
        this.timeProvider = timeProvider;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public Optional<DailyPlanResponse> findDailyPlan(LocalDate date) {
        LocalDate targetDate = date != null ? date : timeProvider.today();
        Optional<StudySchedule> activeSchedule = resolveActiveSchedule();
        Optional<PlanDay> planDayOpt = activeSchedule
                .flatMap(s -> planDayRepository.findByScheduleIdAndCalendarDateWithContext(s.getId(), targetDate));

        if (planDayOpt.isEmpty()) {
            List<PlanDay> fallback = planDayRepository.findAllByCalendarDateWithContext(targetDate);
            planDayOpt = fallback.isEmpty() ? Optional.empty() : Optional.of(fallback.get(0));
        }

        return planDayOpt.map(day -> {
            List<StudyTask> tasks = taskRepository.findByPlanDayIdOrderBySortOrderAscIdAsc(day.getId());
            int totalEst = tasks.stream().mapToInt(StudyTask::getEstMinutes).sum();
            int completed = (int) tasks.stream()
                    .filter(t -> t.getAppCompletionStatus() == TaskCompletionStatus.COMPLETED)
                    .count();
            return new DailyPlanResponse(
                    day.getCalendarDate(),
                    timeProvider.zoneId().getId(),
                    day.getSchedule().getExternalSlug(),
                    day.getSchedule().getDisplayName(),
                    day.getSprint().getSprintNo(),
                    day.getPlanDayNo(),
                    day.getSprintDayNo(),
                    day.isCatchUpDay(),
                    tasks.size(),
                    completed,
                    totalEst,
                    tasks.stream().map(ScheduleQueryService::toTaskResponse).toList()
            );
        });
    }

    @Transactional(readOnly = true)
    public ScheduleOverviewResponse getOverview(String slug) {
        StudySchedule schedule = (slug == null || slug.isBlank())
                ? resolveActiveSchedule().orElseThrow(() -> new ResourceNotFoundException("No study schedule has been imported yet"))
                : scheduleRepository.findByExternalSlug(slug.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Schedule not found for slug: " + slug));

        List<Sprint> sprints = sprintRepository.findByScheduleIdOrderBySprintNoAsc(schedule.getId());
        List<PlanDay> days = planDayRepository.findByScheduleIdOrderByCalendarDateAsc(schedule.getId());
        List<StudyTask> tasks = taskRepository.findByScheduleId(schedule.getId());

        Map<Long, List<PlanDay>> daysBySprint = days.stream()
                .collect(Collectors.groupingBy(d -> d.getSprint().getId()));
        Map<Long, List<StudyTask>> tasksByDay = tasks.stream()
                .collect(Collectors.groupingBy(t -> t.getPlanDay().getId()));

        List<ScheduleOverviewResponse.SprintSummaryResponse> sprintSummaries = sprints.stream().map(sprint -> {
            List<PlanDay> sDays = daysBySprint.getOrDefault(sprint.getId(), List.of());
            List<StudyTask> sTasks = sDays.stream()
                    .flatMap(d -> tasksByDay.getOrDefault(d.getId(), List.of()).stream())
                    .toList();
            int completed = (int) sTasks.stream()
                    .filter(t -> t.getAppCompletionStatus() == TaskCompletionStatus.COMPLETED)
                    .count();
            int est = sTasks.stream().mapToInt(StudyTask::getEstMinutes).sum();
            return new ScheduleOverviewResponse.SprintSummaryResponse(
                    sprint.getSprintNo(),
                    sprint.getStatus(),
                    sprint.getPlannedStartDate(),
                    sprint.getPlannedEndDate(),
                    sDays.size(),
                    sTasks.size(),
                    completed,
                    est
            );
        }).toList();

        int completedTotal = (int) tasks.stream()
                .filter(t -> t.getAppCompletionStatus() == TaskCompletionStatus.COMPLETED)
                .count();
        int resolvedLinksTotal = (int) tasks.stream()
                .filter(StudyTask::isLinkResolved)
                .count();

        return new ScheduleOverviewResponse(
                schedule.getId(),
                schedule.getSourceType(),
                schedule.getExternalSlug(),
                schedule.getDisplayName(),
                schedule.getStatus(),
                schedule.getStartDate(),
                schedule.getInitialCompletionDate(),
                schedule.getCurrentCompletionDate(),
                sprints.size(),
                days.size(),
                tasks.size(),
                completedTotal,
                resolvedLinksTotal,
                schedule.getTotalEstMinutes(),
                schedule.getLastImportedAt(),
                sprintSummaries
        );
    }

    @Transactional
    public TaskResponse updateTaskCompletion(Long taskId, UpdateTaskCompletionRequest request) {
        StudyTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found with id: " + taskId));
        task.updateAppCompletion(request.completionStatus(), request.notes(), timeProvider.now());
        taskRepository.save(task);
        return toTaskResponse(task);
    }

    @Transactional
    public TaskResponse updateTaskLink(Long taskId, UpdateTaskLinkRequest request) {
        StudyTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found with id: " + taskId));
        task.applyResolvedLink(request.url().trim(), request.source(),
                request.verifiedTitle() == null ? task.getTitle() : request.verifiedTitle().trim(),
                timeProvider.now());
        taskRepository.save(task);
        return toTaskResponse(task);
    }

    private Optional<StudySchedule> resolveActiveSchedule() {
        return scheduleRepository.findByExternalSlug(properties.schedule().defaultSlug())
                .or(scheduleRepository::findFirstByOrderByLastImportedAtDesc);
    }

    public static TaskResponse toTaskResponse(StudyTask task) {
        return new TaskResponse(
                task.getId(),
                task.getExternalTaskId(),
                task.getContentId(),
                task.getTitle(),
                task.getContentSlug(),
                task.getContentType(),
                task.getEstMinutes(),
                task.getSourceStatus(),
                task.isRevision(),
                task.isCarriedForward(),
                task.isBacklog(),
                task.getAppCompletionStatus(),
                task.getAppCompletedAt(),
                task.getAppNotes(),
                task.getProblemUrl(),
                task.getProblemSource(),
                task.getLinkStatus()
        );
    }
}
