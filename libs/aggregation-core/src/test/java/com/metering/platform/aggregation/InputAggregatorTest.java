package com.metering.platform.aggregation;

import com.metering.platform.domain.CanonicalInputReading;
import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.InputMetadata;
import com.metering.platform.domain.MetricBehaviour;
import com.metering.platform.domain.SourceType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InputAggregatorTest {
    private final InputAggregator aggregator = new InputAggregator();

    @Test
    void aggregatesNonIncrementalInputUsingFirstValueAfterQuarterWithinFifteenMinutes() {
        InputMetadata input = input(MetricBehaviour.NON_INCREMENTAL, new BigDecimal("10"));
        List<CanonicalInputReading> readings = List.of(
                reading("2025-05-01T10:03:00Z", "50"),
                reading("2025-05-01T10:34:00Z", "80")
        );

        List<InputAggregate15m> result = aggregator.aggregate(
                input,
                readings,
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:45:00Z")
        );

        assertThat(result).extracting(InputAggregate15m::readTimeUtc).containsExactly(
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:30:00Z")
        );
        assertThat(result.get(0).baseValue()).isEqualByComparingTo("50");
        assertThat(result.get(0).value()).isEqualByComparingTo("60");
        assertThat(result.get(0).interpolated()).isFalse();
        assertThat(result.get(1).baseValue()).isEqualByComparingTo("80");
        assertThat(result.get(1).value()).isEqualByComparingTo("90");
    }

    @Test
    void aggregatesIncrementalInputUsingLinearInterpolation() {
        InputMetadata input = input(MetricBehaviour.INCREMENTAL, BigDecimal.ZERO);
        List<CanonicalInputReading> readings = List.of(
                reading("2025-05-01T10:00:00Z", "100"),
                reading("2025-05-01T10:30:00Z", "130")
        );

        List<InputAggregate15m> result = aggregator.aggregate(
                input,
                readings,
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:30:00Z")
        );

        assertThat(result).hasSize(3);
        assertThat(result.get(0).value()).isEqualByComparingTo("100");
        assertThat(result.get(1).value()).isEqualByComparingTo("115.0");
        assertThat(result.get(2).value()).isEqualByComparingTo("130");
    }

    private static InputMetadata input(MetricBehaviour behaviour, BigDecimal initialValue) {
        return new InputMetadata(
                10,
                200L,
                300L,
                400L,
                500L,
                1001,
                "kWh",
                behaviour,
                900,
                initialValue,
                BigDecimal.ONE,
                null,
                null,
                true
        );
    }

    private static CanonicalInputReading reading(String readTime, String value) {
        return new CanonicalInputReading(
                "event-" + readTime,
                "idem-" + readTime,
                10,
                200L,
                300L,
                400L,
                500L,
                1001,
                Instant.parse(readTime),
                Instant.parse(readTime),
                new BigDecimal(value),
                "kWh",
                SourceType.MQTT,
                "provider-a",
                "connector-a",
                "source-" + readTime,
                "UPSERT"
        );
    }
}
