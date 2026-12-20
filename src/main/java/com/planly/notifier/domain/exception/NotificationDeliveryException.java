package com.planly.notifier.domain.exception;

public class NotificationDeliveryException extends DomainException {
    private final boolean transientFailure;
    private final String errorCode;

    public NotificationDeliveryException(String message, boolean transientFailure, String errorCode, Throwable cause) {
        super(message, cause);
        this.transientFailure = transientFailure;
        this.errorCode = errorCode;
    }

    public NotificationDeliveryException(String message, boolean transientFailure, String errorCode) {
        super(message);
        this.transientFailure = transientFailure;
        this.errorCode = errorCode;
    }

    public boolean isTransientFailure() {
        return transientFailure;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
