package com.planly.notifier.domain.port;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Explicit timezone-aware clock abstraction so business logic never depends on the JVM default timezone.
 */
public interface TimeProvider {

    ZoneId zoneId();

    Instant now();

    default LocalDate today() {
        return now().atZone(zoneId()).toLocalDate();
    }
}
