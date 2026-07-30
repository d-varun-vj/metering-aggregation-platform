package com.metering.platform.time;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    void includesTheTimestampWhenTheRangeIsOneAlignedQuarter() {
        Instant quarter = Instant.parse("2025-05-01T00:15:00Z");

        assertThat(QuarterTimeBuckets.inclusiveQuarters(quarter, quarter))
                .containsExactly(quarter);
    }

    @Test
    void legacyRoundUpIgnoresSecondsAndNanosecondsOnAnAlignedQuarterMinute() {
        assertThat(QuarterTimeBuckets.roundUpToQuarter(
                Instant.parse("2025-05-01T00:15:30.123456789Z")
        )).isEqualTo(Instant.parse("2025-05-01T00:15:00Z"));
    }

    @Test
    void rejectsAReversedRange() {
        assertThatThrownBy(() -> QuarterTimeBuckets.inclusiveQuarters(
                Instant.parse("2025-05-01T00:15:00Z"),
                Instant.parse("2025-05-01T00:00:00Z")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("toInclusive must be >= fromInclusive");
    }
}
