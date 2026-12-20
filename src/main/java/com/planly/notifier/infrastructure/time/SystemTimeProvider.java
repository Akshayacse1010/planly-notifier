package com.planly.notifier.infrastructure.time;

import com.planly.notifier.domain.port.TimeProvider;
import com.planly.notifier.infrastructure.config.AppProperties;
import java.time.Instant;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

@Component
public class SystemTimeProvider implements TimeProvider {

    private final ZoneId zoneId;

    public SystemTimeProvider(AppProperties properties) {
        this.zoneId = ZoneId.of(properties.timezone());
    }

    @Override
    public ZoneId zoneId() {
        return zoneId;
    }

    @Override
    public Instant now() {
        return Instant.now();
    }
}
