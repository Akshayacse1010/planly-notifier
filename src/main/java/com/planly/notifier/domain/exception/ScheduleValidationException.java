package com.planly.notifier.domain.exception;

import java.util.List;

public class ScheduleValidationException extends DomainException {
    private final List<String> errors;

    public ScheduleValidationException(String message, List<String> errors) {
        super(message);
        this.errors = List.copyOf(errors);
    }

    public ScheduleValidationException(String message) {
        super(message);
        this.errors = List.of(message);
    }

    public ScheduleValidationException(String message, Throwable cause) {
        super(message, cause);
        this.errors = List.of(message);
    }

    public List<String> getErrors() {
        return errors;
    }
}
