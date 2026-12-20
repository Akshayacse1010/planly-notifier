package com.planly.notifier.application.dto;

import jakarta.validation.constraints.Email;
import java.time.LocalDate;

public record SendTestEmailRequest(
        LocalDate date,
        @Email(message = "recipient must be a valid email address")
        String recipient,
        boolean forceResend
) {}
