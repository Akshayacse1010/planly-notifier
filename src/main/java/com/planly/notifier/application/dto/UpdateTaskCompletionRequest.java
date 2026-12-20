package com.planly.notifier.application.dto;

import com.planly.notifier.domain.enums.TaskCompletionStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateTaskCompletionRequest(
        @NotNull(message = "completionStatus is required")
        TaskCompletionStatus completionStatus,
        @Size(max = 2000, message = "notes cannot exceed 2000 characters")
        String notes
) {}
