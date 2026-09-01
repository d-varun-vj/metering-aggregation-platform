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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
        assertThat(result).extracting(InputAggregate15m::interpolated)
                .containsExactly(false, true, false);
    }

    @Test
    void preservesLegacyTwoStepRoundingForAnExactNonFirstReading() {
        InputAggregate15m aggregate = aggregator.aggregate(
                input(MetricBehaviour.INCREMENTAL, BigDecimal.ZERO),
                List.of(
                        reading("2026-09-01T12:45:00Z", "325729.992719367143486000"),
                        reading("2026-09-01T13:45:00Z", "325730.992719344791744200")
                ),
                Instant.parse("2026-09-01T13:45:00Z"),
                Instant.parse("2026-09-01T13:45:00Z")
        ).get(0);

        assertThat(aggregate.baseValue()).isEqualByComparingTo("325730.9927193447");
        assertThat(aggregate.interpolated()).isFalse();
    }

    @Test
    void doesNotClassifyAnActualReadingAsInterpolatedEvenAcrossALargeGap() {
        InputMetadata input = input(MetricBehaviour.INCREMENTAL, BigDecimal.ZERO);

        List<InputAggregate15m> result = aggregator.aggregate(
                input,
                List.of(
                        reading("2025-05-01T10:00:00Z", "100"),
                        reading("2025-05-01T11:00:00Z", "160")
                ),
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:15:00Z")
        );

        assertThat(result).extracting(InputAggregate15m::interpolated)
                .containsExactly(false, true);
    }

    @Test
    void appliesTheLegacyStrictGreaterThanGapThresholdWithoutFloatingPoint() {
        InputMetadata input = new InputMetadata(
                10, 200L, 300L, 400L, 500L, 1001, "kWh",
                MetricBehaviour.INCREMENTAL, 600, BigDecimal.ZERO, BigDecimal.ONE,
                null, null, true
        );

        InputAggregate15m exactlyAtLimit = aggregator.aggregate(
                input,
                List.of(
                        reading("2025-05-01T09:55:00Z", "0"),
                        reading("2025-05-01T10:10:00Z", "15")
                ),
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:00:00Z")
        ).get(0);
        InputAggregate15m aboveLimit = aggregator.aggregate(
                input,
                List.of(
                        reading("2025-05-01T09:54:59Z", "0"),
                        reading("2025-05-01T10:10:00Z", "15")
                ),
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:00:00Z")
        ).get(0);

        assertThat(exactlyAtLimit.interpolated()).isFalse();
        assertThat(aboveLimit.interpolated()).isTrue();
    }

    @Test
    void preservesLegacySingleReadingExceptionForIncrementalInput() {
        List<InputAggregate15m> result = aggregator.aggregate(
                input(MetricBehaviour.INCREMENTAL, BigDecimal.ZERO),
                List.of(reading("2025-05-01T10:10:00Z", "42")),
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:00:00Z")
        );

        assertThat(result).singleElement().satisfies(aggregate -> {
            assertThat(aggregate.baseValue()).isEqualByComparingTo("42");
            assertThat(aggregate.value()).isEqualByComparingTo("42");
            assertThat(aggregate.interpolated()).isFalse();
        });
    }

    @Test
    void collapsesEquivalentCanonicalDuplicatesButRejectsConflictingValues() {
        InputMetadata input = input(MetricBehaviour.INCREMENTAL, BigDecimal.ZERO);
        CanonicalInputReading duplicate = reading("2025-05-01T10:00:00Z", "100.0");

        assertThat(aggregator.aggregate(
                input,
                List.of(duplicate, reading("2025-05-01T10:00:00Z", "100.00")),
                duplicate.readTimeUtc(),
                duplicate.readTimeUtc()
        )).hasSize(1);

        assertThatThrownBy(() -> aggregator.aggregate(
                input,
                List.of(duplicate, reading("2025-05-01T10:00:00Z", "101")),
                duplicate.readTimeUtc(),
                duplicate.readTimeUtc()
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Conflicting canonical readings")
                .hasMessageContaining("inputId=1001")
                .hasMessageContaining("2025-05-01T10:00:00Z");
    }

    @Test
    void usesBoundaryReadingsOutsideTheRequestedRangeForIncrementalInterpolation() {
        InputMetadata input = input(MetricBehaviour.INCREMENTAL, BigDecimal.ZERO);
        List<CanonicalInputReading> readings = List.of(
                reading("2025-05-01T10:00:00Z", "100"),
                reading("2025-05-01T10:30:00Z", "130")
        );

        List<InputAggregate15m> result = aggregator.aggregate(
                input,
                readings,
                Instant.parse("2025-05-01T10:15:00Z"),
                Instant.parse("2025-05-01T10:15:00Z")
        );

        assertThat(result).singleElement().satisfies(aggregate -> {
            assertThat(aggregate.readTimeUtc()).isEqualTo(Instant.parse("2025-05-01T10:15:00Z"));
            assertThat(aggregate.value()).isEqualByComparingTo("115.0");
            assertThat(aggregate.interpolated()).isTrue();
        });
    }

    @Test
    void preservesBaseInitialAndFinalValuesWithoutApplyingInputMultiplicand() {
        InputMetadata input = new InputMetadata(
                10, 200L, 300L, 400L, 500L, 1001, "kWh",
                MetricBehaviour.INCREMENTAL, 900, new BigDecimal("10"), new BigDecimal("2"),
                null, null, true
        );
        List<CanonicalInputReading> readings = List.of(
                reading("2025-05-01T10:00:00Z", "100"),
                reading("2025-05-01T10:30:00Z", "130")
        );

        InputAggregate15m aggregate = aggregator.aggregate(
                input,
                readings,
                Instant.parse("2025-05-01T10:15:00Z"),
                Instant.parse("2025-05-01T10:15:00Z")
        ).get(0);

        assertThat(aggregate.baseValue()).isEqualByComparingTo("115");
        assertThat(aggregate.initialValue()).isEqualByComparingTo("10");
        assertThat(aggregate.value()).isEqualByComparingTo("125");
    }

    @Test
    void interpolatesUsingLegacyScaleTenHalfUpArithmetic() {
        InputAggregate15m aggregate = aggregator.aggregate(
                input(MetricBehaviour.INCREMENTAL, BigDecimal.ZERO),
                List.of(
                        reading("2025-05-01T09:59:58Z", "0"),
                        reading("2025-05-01T10:00:05Z", "1")
                ),
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:00:00Z")
        ).get(0);

        assertThat(aggregate.baseValue()).isEqualTo(new BigDecimal("0.2857142857"));
        assertThat(aggregate.value()).isEqualTo(new BigDecimal("0.2857142857"));
    }

    @Test
    void acceptsNonIncrementalReadingStrictlyBeforeFifteenMinuteCutoff() {
        List<InputAggregate15m> result = aggregator.aggregate(
                input(MetricBehaviour.NON_INCREMENTAL, BigDecimal.ZERO),
                List.of(reading("2025-05-01T10:14:59Z", "50")),
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:00:00Z")
        );

        assertThat(result).singleElement().satisfies(aggregate ->
                assertThat(aggregate.value()).isEqualByComparingTo("50"));
    }

    @Test
    void rejectsNonIncrementalReadingExactlyAtFifteenMinuteCutoff() {
        List<InputAggregate15m> result = aggregator.aggregate(
                input(MetricBehaviour.NON_INCREMENTAL, BigDecimal.ZERO),
                List.of(reading("2025-05-01T10:15:00Z", "50")),
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:00:00Z")
        );

        assertThat(result).isEmpty();
    }

    @Test
    void usesTheFirstEligibleNonIncrementalReadingRegardlessOfInputOrder() {
        List<InputAggregate15m> result = aggregator.aggregate(
                input(MetricBehaviour.NON_INCREMENTAL, BigDecimal.ZERO),
                List.of(
                        reading("2025-05-01T10:05:00Z", "50"),
                        reading("2025-05-01T10:03:00Z", "40")
                ),
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:00:00Z")
        );

        assertThat(result).singleElement().satisfies(aggregate ->
                assertThat(aggregate.value()).isEqualByComparingTo("40"));
    }

    @Test
    void honoursInclusiveInputActivityBounds() {
        InputMetadata input = new InputMetadata(
                10, 200L, 300L, 400L, 500L, 1001, "kWh",
                MetricBehaviour.NON_INCREMENTAL, 900, BigDecimal.ZERO, BigDecimal.ONE,
                Instant.parse("2025-05-01T10:15:00Z"),
                Instant.parse("2025-05-01T10:30:00Z"),
                true
        );
        List<CanonicalInputReading> readings = List.of(
                reading("2025-05-01T10:00:00Z", "0"),
                reading("2025-05-01T10:15:00Z", "15"),
                reading("2025-05-01T10:30:00Z", "30"),
                reading("2025-05-01T10:45:00Z", "45")
        );

        List<InputAggregate15m> result = aggregator.aggregate(
                input,
                readings,
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:45:00Z")
        );

        assertThat(result).extracting(InputAggregate15m::readTimeUtc).containsExactly(
                Instant.parse("2025-05-01T10:15:00Z"),
                Instant.parse("2025-05-01T10:30:00Z")
        );
    }

    @Test
    void ignoresReadingsForAnotherClientOrInput() {
        List<CanonicalInputReading> readings = List.of(
                reading(99, 1001, "2025-05-01T10:03:00Z", "50"),
                reading(10, 9999, "2025-05-01T10:03:00Z", "60")
        );

        List<InputAggregate15m> result = aggregator.aggregate(
                input(MetricBehaviour.NON_INCREMENTAL, BigDecimal.ZERO),
                readings,
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:00:00Z")
        );

        assertThat(result).isEmpty();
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
        return reading(10, 1001, readTime, value);
    }

    private static CanonicalInputReading reading(long clientId, long inputId, String readTime, String value) {
        return new CanonicalInputReading(
                "event-" + readTime,
                "idem-" + readTime,
                clientId,
                200L,
                300L,
                400L,
                500L,
                inputId,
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
