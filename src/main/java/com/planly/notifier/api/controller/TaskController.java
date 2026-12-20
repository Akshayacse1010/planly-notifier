package com.planly.notifier.api.controller;

import com.planly.notifier.application.dto.TaskResponse;
import com.planly.notifier.application.dto.UpdateTaskCompletionRequest;
import com.planly.notifier.application.dto.UpdateTaskLinkRequest;
import com.planly.notifier.application.service.ProblemLinkResolutionService;
import com.planly.notifier.application.service.ScheduleQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/tasks")
@Tag(name = "Tasks", description = "Update application-side completion status and verified problem links")
public class TaskController {

    private final ScheduleQueryService scheduleQueryService;
    private final ProblemLinkResolutionService linkResolutionService;

    public TaskController(ScheduleQueryService scheduleQueryService,
                          ProblemLinkResolutionService linkResolutionService) {
        this.scheduleQueryService = scheduleQueryService;
        this.linkResolutionService = linkResolutionService;
    }

    @PatchMapping("/{taskId}/completion")
    @Operation(summary = "Update application-side task completion status (preserved across schedule re-imports)")
    public TaskResponse updateCompletion(@PathVariable Long taskId,
                                         @Valid @RequestBody UpdateTaskCompletionRequest request) {
        return scheduleQueryService.updateTaskCompletion(taskId, request);
    }

    @PutMapping("/{taskId}/resource-link")
    @Operation(summary = "Assign or update a verified TUF or LeetCode URL for a task")
    public TaskResponse updateLink(@PathVariable Long taskId,
                                   @Valid @RequestBody UpdateTaskLinkRequest request) {
        return scheduleQueryService.updateTaskLink(taskId, request);
    }

    @PostMapping("/resolve-links")
    @Operation(summary = "Run batch problem link resolution against the verified link catalog for unlinked tasks")
    public ProblemLinkResolutionService.ResolutionSummary resolveUnlinkedTasks() {
        return linkResolutionService.resolveUnlinkedTasks();
    }
}
