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

    private static MeasurementMetadata measurement(MetricBehaviour behaviour) {
        return new MeasurementMetadata(
                10,
                20,
                30,
                9001,
                MeasurementKind.VIRTUAL,
                behaviour,
                ZoneId.of("Europe/Warsaw"),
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
        return new InputAggregate15m(
                10,
                inputId,
                readTime,
                new BigDecimal(value),
                BigDecimal.ZERO,
                new BigDecimal(value),
                interpolated
        );
    }
}
