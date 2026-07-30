package com.metering.platform.aggregation;

import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.InputMetadata;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementInputDependency;
import com.metering.platform.domain.MeasurementKind;
import com.metering.platform.domain.MeasurementMetadata;
import com.metering.platform.domain.MetricBehaviour;
import com.metering.platform.domain.Sign;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MeasurementAggregatorTest {
    private final MeasurementAggregator aggregator = new MeasurementAggregator();

    @Test
    void aggregatesNonIncrementalVirtualMeasurementUsingSignAndFactor() {
        MeasurementMetadata measurement = measurement(MetricBehaviour.NON_INCREMENTAL);
        List<MeasurementInputDependency> dependencies = List.of(
                new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true),
                new MeasurementInputDependency(1002, Sign.MINUS, new BigDecimal("0.5"), true)
        );
        Map<Long, InputMetadata> metadata = Map.of(
                1001L, input(1001),
                1002L, input(1002)
        );
        Instant t = Instant.parse("2025-05-01T10:00:00Z");
        List<InputAggregate15m> inputs = List.of(
                inputAgg(1001, t, "100", false),
                inputAgg(1002, t, "20", false)
        );

        List<MeasurementAggregate15m> result = aggregator.aggregate(measurement, dependencies, metadata, inputs, t, t);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).value()).isEqualByComparingTo("90.0");
        assertThat(result.get(0).consumption()).isEqualByComparingTo("90.0");
        assertThat(result.get(0).valueIncompleteQualityPercent()).isEqualByComparingTo("100.00");
        assertThat(result.get(0).qualityPercent()).isEqualByComparingTo("100.00");
    }

    @Test
    void marksMissingInputAsIncompleteAndInterpolatedForMeasurementQuality() {
        MeasurementMetadata measurement = measurement(MetricBehaviour.NON_INCREMENTAL);
        List<MeasurementInputDependency> dependencies = List.of(
                new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true),
                new MeasurementInputDependency(1002, Sign.PLUS, BigDecimal.ONE, true)
        );
        Map<Long, InputMetadata> metadata = Map.of(
                1001L, input(1001),
                1002L, input(1002)
        );
        Instant t = Instant.parse("2025-05-01T10:00:00Z");
        List<InputAggregate15m> inputs = List.of(inputAgg(1001, t, "100", false));

        List<MeasurementAggregate15m> result = aggregator.aggregate(measurement, dependencies, metadata, inputs, t, t);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).value()).isEqualByComparingTo("100");
        assertThat(result.get(0).valueIncompleteQualityPercent()).isEqualByComparingTo("50.00");
        assertThat(result.get(0).valueInterpolatedQualityPercent()).isEqualByComparingTo("50.00");
        assertThat(result.get(0).consumptionIncompleteQualityPercent()).isEqualByComparingTo("50.00");
        assertThat(result.get(0).consumptionInterpolatedQualityPercent()).isEqualByComparingTo("50.00");
        assertThat(result.get(0).qualityPercent()).isEqualByComparingTo("50.00");
    }

    @Test
    void calculatesIncrementalMeasurementConsumptionFromNextQuarterMinusCurrentQuarter() {
        MeasurementMetadata measurement = measurement(MetricBehaviour.INCREMENTAL);
        List<MeasurementInputDependency> dependencies = List.of(
                new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true)
        );
        Map<Long, InputMetadata> metadata = Map.of(1001L, input(1001));
        Instant t = Instant.parse("2025-05-01T10:00:00Z");
        Instant next = Instant.parse("2025-05-01T10:15:00Z");
        List<InputAggregate15m> inputs = List.of(
                inputAgg(1001, t, "100", false),
                inputAgg(1001, next, "112", false)
        );

        List<MeasurementAggregate15m> result = aggregator.aggregate(measurement, dependencies, metadata, inputs, t, t);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).value()).isEqualByComparingTo("100");
        assertThat(result.get(0).consumption()).isEqualByComparingTo("12");
        assertThat(result.get(0).consumptionIncompleteQualityPercent()).isEqualByComparingTo("100.00");
    }

    @Test
    void aggregatesAutomaticMeasurementUsingTheSingleInputDependencyModel() {
        MeasurementMetadata measurement = measurement(
                MetricBehaviour.NON_INCREMENTAL,
                MeasurementKind.AUTOMATIC,
                ZoneId.of("UTC")
        );
        Instant t = Instant.parse("2025-05-01T10:00:00Z");

        List<MeasurementAggregate15m> result = aggregator.aggregate(
                measurement,
                List.of(new MeasurementInputDependency(1001, Sign.MINUS, new BigDecimal("1.5"), true)),
                Map.of(1001L, input(1001)),
                List.of(inputAgg(1001, t, "20", false)),
                t,
                t
        );

        assertThat(result).singleElement().satisfies(aggregate -> {
            assertThat(aggregate.value()).isEqualByComparingTo("-30.0");
            assertThat(aggregate.consumption()).isEqualByComparingTo("-30.0");
        });
    }

    @Test
    void appliesDifferentDependencySignAndFactorToTheSameInputForDifferentMeasurements() {
        Instant t = Instant.parse("2025-05-01T10:00:00Z");
        List<InputAggregate15m> inputs = List.of(inputAgg(1001, t, "20", false));
        Map<Long, InputMetadata> metadata = Map.of(1001L, input(1001));

        MeasurementAggregate15m plus = aggregator.aggregate(
                measurement(MetricBehaviour.NON_INCREMENTAL),
                List.of(new MeasurementInputDependency(1001, Sign.PLUS, new BigDecimal("2"), true)),
                metadata,
                inputs,
                t,
                t
        ).get(0);
        MeasurementAggregate15m minus = aggregator.aggregate(
                measurement(MetricBehaviour.NON_INCREMENTAL),
                List.of(new MeasurementInputDependency(1001, Sign.MINUS, new BigDecimal("0.5"), true)),
                metadata,
                inputs,
                t,
                t
        ).get(0);

        assertThat(plus.value()).isEqualByComparingTo("40");
        assertThat(minus.value()).isEqualByComparingTo("-10.0");
    }

    @Test
    void appliesDependencySignAndFactorToEachIncrementalInputDelta() {
        MeasurementMetadata measurement = measurement(MetricBehaviour.INCREMENTAL);
        Instant t = Instant.parse("2025-05-01T10:00:00Z");
        Instant next = Instant.parse("2025-05-01T10:15:00Z");
        List<MeasurementInputDependency> dependencies = List.of(
                new MeasurementInputDependency(1001, Sign.PLUS, new BigDecimal("2"), true),
                new MeasurementInputDependency(1002, Sign.MINUS, new BigDecimal("0.5"), true)
        );
        List<InputAggregate15m> inputs = List.of(
                inputAgg(1001, t, "100", false),
                inputAgg(1001, next, "112", false),
                inputAgg(1002, t, "40", false),
                inputAgg(1002, next, "50", false)
        );

        MeasurementAggregate15m aggregate = aggregator.aggregate(
                measurement,
                dependencies,
                Map.of(1001L, input(1001), 1002L, input(1002)),
                inputs,
                t,
                t
        ).get(0);

        assertThat(aggregate.value()).isEqualByComparingTo("180.0");
        assertThat(aggregate.consumption()).isEqualByComparingTo("19.0");
    }

    @Test
    void preservesLegacyBigDecimalPrecisionForDependencyFactor() {
        Instant t = Instant.parse("2025-05-01T10:00:00Z");

        MeasurementAggregate15m aggregate = aggregator.aggregate(
                measurement(MetricBehaviour.NON_INCREMENTAL),
                List.of(new MeasurementInputDependency(
                        1001,
                        Sign.PLUS,
                        new BigDecimal("1.00000000000000000001"),
                        true
                )),
                Map.of(1001L, input(1001)),
                List.of(inputAgg(1001, t, "10000000000000000000", false)),
                t,
                t
        ).get(0);

        assertThat(aggregate.value()).isEqualByComparingTo("10000000000000000000.10000000000000000000");
    }

    @Test
    void preservesLegacyNonIncrementalNullRowWhenAllCurrentInputValuesAreMissing() {
        Instant t = Instant.parse("2025-05-01T10:00:00Z");

        List<MeasurementAggregate15m> result = aggregator.aggregate(
                measurement(MetricBehaviour.NON_INCREMENTAL),
                List.of(new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true)),
                Map.of(1001L, input(1001)),
                List.of(),
                t,
                t
        );

        assertThat(result).singleElement().satisfies(aggregate -> {
            assertThat(aggregate.value()).isNull();
            assertThat(aggregate.consumption()).isNull();
            assertThat(aggregate.valueIncompleteQualityPercent())
                    .isEqualTo(new BigDecimal("0.0000000000"));
            assertThat(aggregate.valueInterpolatedQualityPercent())
                    .isEqualTo(new BigDecimal("0.0000000000"));
        });
    }

    @Test
    void preservesLegacyIncrementalNullRowWhenCurrentValueIsMissing() {
        Instant t = Instant.parse("2025-05-01T10:00:00Z");
        Instant next = Instant.parse("2025-05-01T10:15:00Z");

        List<MeasurementAggregate15m> result = aggregator.aggregate(
                measurement(MetricBehaviour.INCREMENTAL),
                List.of(new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true)),
                Map.of(1001L, input(1001)),
                List.of(inputAgg(1001, next, "112", false)),
                t,
                t
        );

        assertThat(result).singleElement().satisfies(aggregate -> {
            assertThat(aggregate.value()).isNull();
            assertThat(aggregate.consumption()).isNull();
            assertThat(aggregate.valueIncompleteQualityPercent())
                    .isEqualTo(new BigDecimal("0.0000000000"));
            assertThat(aggregate.consumptionIncompleteQualityPercent())
                    .isEqualTo(new BigDecimal("50.0000000000"));
            assertThat(aggregate.consumptionInterpolatedQualityPercent())
                    .isEqualTo(new BigDecimal("50.0000000000"));
        });
    }

    @Test
    void sumsOnlyLegacyPerInputDeltasWhenInputsArePartiallyMissing() {
        MeasurementMetadata measurement = measurement(MetricBehaviour.INCREMENTAL);
        List<MeasurementInputDependency> dependencies = List.of(
                new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true),
                new MeasurementInputDependency(1002, Sign.PLUS, BigDecimal.ONE, true)
        );
        Map<Long, InputMetadata> metadata = Map.of(
                1001L, input(1001),
                1002L, input(1002)
        );
        Instant t = Instant.parse("2025-05-01T10:00:00Z");
        Instant next = Instant.parse("2025-05-01T10:15:00Z");
        List<InputAggregate15m> inputs = List.of(
                inputAgg(1001, t, "100", false),
                inputAgg(1001, next, "112", true),
                inputAgg(1002, next, "50", false)
        );

        MeasurementAggregate15m aggregate = aggregator.aggregate(
                measurement, dependencies, metadata, inputs, t, t
        ).get(0);

        assertThat(aggregate.value()).isEqualByComparingTo("100");
        assertThat(aggregate.consumption()).isEqualByComparingTo("12");
        assertThat(aggregate.valueIncompleteQualityPercent()).isEqualByComparingTo("50.00");
        assertThat(aggregate.valueInterpolatedQualityPercent()).isEqualByComparingTo("50.00");
        assertThat(aggregate.consumptionIncompleteQualityPercent()).isEqualByComparingTo("75.00");
        assertThat(aggregate.consumptionInterpolatedQualityPercent()).isEqualByComparingTo("50.00");
        assertThat(aggregate.qualityPercent()).isEqualByComparingTo("50.00");
    }

    @Test
    void returnsNullLegacyConsumptionWhenNoInputHasBothQuarterValues() {
        MeasurementMetadata measurement = measurement(MetricBehaviour.INCREMENTAL);
        Instant t = Instant.parse("2025-05-01T10:00:00Z");

        MeasurementAggregate15m aggregate = aggregator.aggregate(
                measurement,
                List.of(new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true)),
                Map.of(1001L, input(1001)),
                List.of(inputAgg(1001, t, "100", false)),
                t,
                t
        ).get(0);

        assertThat(aggregate.value()).isEqualByComparingTo("100");
        assertThat(aggregate.consumption()).isNull();
        assertThat(aggregate.consumptionIncompleteQualityPercent()).isEqualByComparingTo("50.00");
        assertThat(aggregate.consumptionInterpolatedQualityPercent()).isEqualByComparingTo("50.00");
    }

    @Test
    void excludesAnInputFromLegacyConsumptionWhenItIsNotActiveAtTheNextQuarter() {
        MeasurementMetadata measurement = measurement(MetricBehaviour.INCREMENTAL);
        Instant t = Instant.parse("2025-05-01T10:00:00Z");
        Instant next = Instant.parse("2025-05-01T10:15:00Z");
        InputMetadata endingAtCurrentQuarter = new InputMetadata(
                10, 200L, 300L, 400L, 500L, 1002, "kWh",
                MetricBehaviour.NON_INCREMENTAL, 900, BigDecimal.ZERO, BigDecimal.ONE,
                null, t, true
        );
        List<MeasurementInputDependency> dependencies = List.of(
                new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true),
                new MeasurementInputDependency(1002, Sign.PLUS, BigDecimal.ONE, true)
        );
        List<InputAggregate15m> inputs = List.of(
                inputAgg(1001, t, "100", false),
                inputAgg(1001, next, "112", false),
                inputAgg(1002, t, "50", false),
                inputAgg(1002, next, "999", false)
        );

        MeasurementAggregate15m aggregate = aggregator.aggregate(
                measurement,
                dependencies,
                Map.of(1001L, input(1001), 1002L, endingAtCurrentQuarter),
                inputs,
                t,
                t
        ).get(0);

        assertThat(aggregate.value()).isEqualByComparingTo("150");
        assertThat(aggregate.consumption()).isEqualByComparingTo("12");
        assertThat(aggregate.consumptionIncompleteQualityPercent()).isEqualByComparingTo("100.00");
        assertThat(aggregate.consumptionInterpolatedQualityPercent()).isEqualByComparingTo("100.00");
    }

    @Test
    void ignoresInputAggregatesBelongingToAnotherClient() {
        MeasurementMetadata measurement = measurement(MetricBehaviour.NON_INCREMENTAL);
        Instant t = Instant.parse("2025-05-01T10:00:00Z");
        List<InputAggregate15m> inputs = List.of(
                inputAgg(10, 1001, t, "100", false),
                inputAgg(99, 1001, t, "999", false)
        );

        MeasurementAggregate15m aggregate = aggregator.aggregate(
                measurement,
                List.of(new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true)),
                Map.of(1001L, input(1001)),
                inputs,
                t,
                t
        ).get(0);

        assertThat(aggregate.value()).isEqualByComparingTo("100");
    }

    @Test
    void honoursInclusiveMeasurementAndInputActivityBounds() {
        Instant start = Instant.parse("2025-05-01T10:15:00Z");
        Instant end = Instant.parse("2025-05-01T10:30:00Z");
        MeasurementMetadata measurement = new MeasurementMetadata(
                10, 20, 30, 9001, MeasurementKind.VIRTUAL, MetricBehaviour.NON_INCREMENTAL,
                ZoneId.of("UTC"), start, end, true
        );
        InputMetadata input = new InputMetadata(
                10, 200L, 300L, 400L, 500L, 1001, "kWh",
                MetricBehaviour.NON_INCREMENTAL, 900, BigDecimal.ZERO, BigDecimal.ONE,
                start, end, true
        );
        List<InputAggregate15m> inputs = List.of(
                inputAgg(1001, Instant.parse("2025-05-01T10:00:00Z"), "0", false),
                inputAgg(1001, start, "15", false),
                inputAgg(1001, end, "30", false),
                inputAgg(1001, Instant.parse("2025-05-01T10:45:00Z"), "45", false)
        );

        List<MeasurementAggregate15m> result = aggregator.aggregate(
                measurement,
                List.of(new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true)),
                Map.of(1001L, input),
                inputs,
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T10:45:00Z")
        );

        assertThat(result).extracting(MeasurementAggregate15m::readTimeUtc)
                .containsExactly(start, end);
    }

    @Test
    void storesMeasurementTimestampInTheConfiguredTimezone() {
        MeasurementMetadata measurement = measurement(MetricBehaviour.NON_INCREMENTAL);
        Instant t = Instant.parse("2025-05-01T10:00:00Z");

        MeasurementAggregate15m aggregate = aggregator.aggregate(
                measurement,
                List.of(new MeasurementInputDependency(1001, Sign.PLUS, BigDecimal.ONE, true)),
                Map.of(1001L, input(1001)),
                List.of(inputAgg(1001, t, "100", false)),
                t,
                t
        ).get(0);

        assertThat(aggregate.readTimeUtc()).isEqualTo(t);
        assertThat(aggregate.readTimeLocal()).isEqualTo(LocalDateTime.parse("2025-05-01T12:00:00"));
        assertThat(aggregate.timeZone()).isEqualTo(ZoneId.of("Europe/Warsaw"));
    }

    @Test
    void preservesUtcAndZoneToDisambiguateTheRepeatedLocalTimeAtDstEnd() {
        MeasurementMetadata measurement = measurement(
                MetricBehaviour.NON_INCREMENTAL,
                MeasurementKind.VIRTUAL,
                ZoneId.of("Europe/London")
        );
        Instant firstOccurrence = Instant.parse("2025-10-26T00:30:00Z");
        Instant secondOccurrence = Instant.parse("2025-10-26T01:30:00Z");
        MeasurementInputDependency dependency = new MeasurementInputDependency(
                1001, Sign.PLUS, BigDecimal.ONE, true
        );

        MeasurementAggregate15m first = aggregator.aggregate(
                measurement,
                List.of(dependency),
                Map.of(1001L, input(1001)),
                List.of(inputAgg(1001, firstOccurrence, "100", false)),
                firstOccurrence,
                firstOccurrence
        ).get(0);
        MeasurementAggregate15m second = aggregator.aggregate(
                measurement,
                List.of(dependency),
                Map.of(1001L, input(1001)),
                List.of(inputAgg(1001, secondOccurrence, "110", false)),
                secondOccurrence,
                secondOccurrence
        ).get(0);

        assertThat(first.readTimeLocal()).isEqualTo(LocalDateTime.parse("2025-10-26T01:30:00"));
        assertThat(second.readTimeLocal()).isEqualTo(first.readTimeLocal());
        assertThat(first.readTimeUtc()).isNotEqualTo(second.readTimeUtc());
        assertThat(first.timeZone()).isEqualTo(ZoneId.of("Europe/London"));
        assertThat(second.timeZone()).isEqualTo(ZoneId.of("Europe/London"));
    }

    private static MeasurementMetadata measurement(MetricBehaviour behaviour) {
        return measurement(behaviour, MeasurementKind.VIRTUAL, ZoneId.of("Europe/Warsaw"));
    }

    private static MeasurementMetadata measurement(
            MetricBehaviour behaviour,
            MeasurementKind kind,
            ZoneId timeZone
    ) {
        return new MeasurementMetadata(
                10,
                20,
                30,
                9001,
                kind,
                behaviour,
                timeZone,
                null,
                null,
                true
        );
    }

    private static InputMetadata input(long inputId) {
        return new InputMetadata(
                10,
                200L,
                300L,
                400L,
                500L,
                inputId,
                "kWh",
                MetricBehaviour.NON_INCREMENTAL,
                900,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                null,
                null,
                true
        );
    }

    private static InputAggregate15m inputAgg(long inputId, Instant readTime, String value, boolean interpolated) {
        return inputAgg(10, inputId, readTime, value, interpolated);
    }

    private static InputAggregate15m inputAgg(
            long clientId,
            long inputId,
            Instant readTime,
            String value,
            boolean interpolated
    ) {
        return new InputAggregate15m(
                clientId,
                inputId,
                readTime,
                new BigDecimal(value),
                BigDecimal.ZERO,
                new BigDecimal(value),
                interpolated
        );
    }
}
