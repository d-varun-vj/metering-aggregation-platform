package com.metering.platform.time;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuarterTimeBucketsTest {
    @Test
    void generatesInclusiveQuarterTimestamps() {
        List<Instant> quarters = QuarterTimeBuckets.inclusiveQuarters(
                Instant.parse("2025-05-01T00:00:00Z"),
                Instant.parse("2025-05-01T00:30:00Z")
        );

        assertThat(quarters).containsExactly(
                Instant.parse("2025-05-01T00:00:00Z"),
                Instant.parse("2025-05-01T00:15:00Z"),
                Instant.parse("2025-05-01T00:30:00Z")
        );
    }

    @Test
    void roundsRangeToQuarterBoundaries() {
        List<Instant> quarters = QuarterTimeBuckets.inclusiveQuarters(
                Instant.parse("2025-05-01T00:02:00Z"),
                Instant.parse("2025-05-01T00:16:00Z")
        );

        assertThat(quarters).containsExactly(
                Instant.parse("2025-05-01T00:00:00Z"),
                Instant.parse("2025-05-01T00:15:00Z"),
                Instant.parse("2025-05-01T00:30:00Z")
        );
    }
}
