package com.planly.notifier.infrastructure.time;

import static org.assertj.core.api.Assertions.assertThat;

import com.planly.notifier.domain.port.TimeProvider;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class IstTimezoneTest {

    @Test
    void convertsUtcBoundaryAccuratelyToAsiaKolkataDate() {
        ZoneId ist = ZoneId.of("Asia/Kolkata");

        // 18:29:59 UTC == 23:59:59 IST on Dec 19
        TimeProvider beforeMidnightIst = fixed(ist, Instant.parse("2026-12-19T18:29:59Z"));
        assertThat(beforeMidnightIst.today()).isEqualTo(LocalDate.of(2026, 12, 19));

        // 18:30:00 UTC == 00:00:00 IST on Dec 20
        TimeProvider atMidnightIst = fixed(ist, Instant.parse("2026-12-19T18:30:00Z"));
        assertThat(atMidnightIst.today()).isEqualTo(LocalDate.of(2026, 12, 20));

        // 02:30:00 UTC == 08:00:00 IST on Dec 20 (Render Cron schedule)
        TimeProvider cronTime = fixed(ist, Instant.parse("2026-12-20T02:30:00Z"));
        assertThat(cronTime.today()).isEqualTo(LocalDate.of(2026, 12, 20));
    }

    private TimeProvider fixed(ZoneId zoneId, Instant instant) {
        return new TimeProvider() {
            @Override
            public ZoneId zoneId() { return zoneId; }
            @Override
            public Instant now() { return instant; }
        };
    }
}
