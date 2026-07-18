package com.metering.platform.aggregation;

import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.InputMetadata;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementInputDependency;
import com.metering.platform.domain.MeasurementMetadata;
import com.metering.platform.domain.MetricBehaviour;
import com.metering.platform.quality.QualityCalculator;
import com.metering.platform.time.QuarterTimeBuckets;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class MeasurementAggregator {
    private static final MathContext MC = new MathContext(18, RoundingMode.HALF_UP);

    public List<MeasurementAggregate15m> aggregate(
            MeasurementMetadata measurement,
            List<MeasurementInputDependency> dependencies,
            Map<Long, InputMetadata> inputMetadataById,
            List<InputAggregate15m> inputAggregates,
            Instant fromInclusive,
            Instant toInclusive
    ) {
        Objects.requireNonNull(measurement, "measurement is required");
        Objects.requireNonNull(dependencies, "dependencies are required");
        Objects.requireNonNull(inputMetadataById, "inputMetadataById is required");
        Objects.requireNonNull(inputAggregates, "inputAggregates is required");

        Map<Long, Map<Instant, InputAggregate15m>> byInputAndTime = index(inputAggregates);
        if (measurement.behaviour() == MetricBehaviour.INCREMENTAL) {
            return aggregateIncremental(measurement, dependencies, inputMetadataById, byInputAndTime, fromInclusive, toInclusive);
        }
        return aggregateNonIncremental(measurement, dependencies, inputMetadataById, byInputAndTime, fromInclusive, toInclusive);
    }

    private List<MeasurementAggregate15m> aggregateNonIncremental(
            MeasurementMetadata measurement,
            List<MeasurementInputDependency> dependencies,
            Map<Long, InputMetadata> inputMetadataById,
            Map<Long, Map<Instant, InputAggregate15m>> byInputAndTime,
            Instant fromInclusive,
            Instant toInclusive
    ) {
        List<MeasurementAggregate15m> result = new ArrayList<>();
        for (Instant quarter : QuarterTimeBuckets.inclusiveQuarters(fromInclusive, toInclusive)) {
            if (!measurement.isActiveAt(quarter)) {
                continue;
            }
            BucketValueQuality bucket = valueAt(dependencies, inputMetadataById, byInputAndTime, quarter);
            if (bucket.activeInputCount == 0) {
                continue;
            }
            BigDecimal quality = QualityCalculator.min(
                    bucket.valueInterpolatedQualityPercent,
                    bucket.valueIncompleteQualityPercent,
                    bucket.valueInterpolatedQualityPercent,
                    bucket.valueIncompleteQualityPercent
            );
            result.add(new MeasurementAggregate15m(
                    measurement.clientId(),
                    measurement.locationId(),
                    measurement.groupId(),
                    measurement.measurementId(),
                    quarter,
                    LocalDateTime.ofInstant(quarter, measurement.timeZone()),
                    measurement.timeZone(),
                    bucket.value,
                    bucket.value,
                    bucket.valueInterpolatedQualityPercent,
                    bucket.valueIncompleteQualityPercent,
                    bucket.valueInterpolatedQualityPercent,
                    bucket.valueIncompleteQualityPercent,
                    quality
            ));
        }
        return result;
    }

    private List<MeasurementAggregate15m> aggregateIncremental(
            MeasurementMetadata measurement,
            List<MeasurementInputDependency> dependencies,
            Map<Long, InputMetadata> inputMetadataById,
            Map<Long, Map<Instant, InputAggregate15m>> byInputAndTime,
            Instant fromInclusive,
            Instant toInclusive
    ) {
        List<MeasurementAggregate15m> result = new ArrayList<>();
        for (Instant quarter : QuarterTimeBuckets.inclusiveQuarters(fromInclusive, toInclusive)) {
            if (!measurement.isActiveAt(quarter)) {
                continue;
            }
            BucketValueQuality current = valueAt(dependencies, inputMetadataById, byInputAndTime, quarter);
            Instant nextQuarter = quarter.plusSeconds(QuarterTimeBuckets.QUARTER_MINUTES * 60);
            BucketValueQuality next = valueAt(dependencies, inputMetadataById, byInputAndTime, nextQuarter);
            if (current.activeInputCount == 0) {
                continue;
            }

            BigDecimal consumption = null;
            long requiredConsumptionPoints = 0;
            long missingConsumptionPoints = 0;
            long interpolatedOrMissingConsumptionPoints = 0;
            BigDecimal consumptionSum = BigDecimal.ZERO;
            boolean anyContribution = false;

            for (MeasurementInputDependency dependency : dependencies) {
                InputMetadata inputMetadata = inputMetadataById.get(dependency.inputId());
                if (inputMetadata == null || !inputMetadata.isActiveAt(quarter)) {
                    continue;
                }
                requiredConsumptionPoints += 2;
                InputAggregate15m currentInput = get(byInputAndTime, dependency.inputId(), quarter).orElse(null);
                InputAggregate15m nextInput = get(byInputAndTime, dependency.inputId(), nextQuarter).orElse(null);
                boolean currentMissing = currentInput == null;
                boolean nextMissing = nextInput == null;
                if (currentMissing) {
                    missingConsumptionPoints++;
                }
                if (nextMissing) {
                    missingConsumptionPoints++;
                }
                if (currentMissing || (currentInput != null && currentInput.interpolated())) {
                    interpolatedOrMissingConsumptionPoints++;
                }
                if (nextMissing || (nextInput != null && nextInput.interpolated())) {
                    interpolatedOrMissingConsumptionPoints++;
                }
                if (currentInput != null && nextInput != null) {
                    BigDecimal delta = nextInput.value().subtract(currentInput.value(), MC);
                    consumptionSum = consumptionSum.add(delta.multiply(dependency.signedFactor(), MC), MC);
                    anyContribution = true;
                }
            }
            if (anyContribution) {
                consumption = consumptionSum;
            }
            BigDecimal consumptionIncompleteQuality = QualityCalculator.percent(
                    requiredConsumptionPoints - missingConsumptionPoints,
                    requiredConsumptionPoints
            );
            BigDecimal consumptionInterpolatedQuality = QualityCalculator.percent(
                    requiredConsumptionPoints - interpolatedOrMissingConsumptionPoints,
                    requiredConsumptionPoints
            );
            BigDecimal quality = QualityCalculator.min(
                    current.valueInterpolatedQualityPercent,
                    current.valueIncompleteQualityPercent,
                    consumptionInterpolatedQuality,
                    consumptionIncompleteQuality
            );
            result.add(new MeasurementAggregate15m(
                    measurement.clientId(),
                    measurement.locationId(),
                    measurement.groupId(),
                    measurement.measurementId(),
                    quarter,
                    LocalDateTime.ofInstant(quarter, measurement.timeZone()),
                    measurement.timeZone(),
                    current.value,
                    consumption,
                    current.valueInterpolatedQualityPercent,
                    current.valueIncompleteQualityPercent,
                    consumptionInterpolatedQuality,
                    consumptionIncompleteQuality,
                    quality
            ));
        }
        return result;
    }

    private BucketValueQuality valueAt(
            List<MeasurementInputDependency> dependencies,
            Map<Long, InputMetadata> inputMetadataById,
            Map<Long, Map<Instant, InputAggregate15m>> byInputAndTime,
            Instant quarter
    ) {
        BigDecimal value = BigDecimal.ZERO;
        long active = 0;
        long missing = 0;
        long interpolatedOrMissing = 0;
        boolean anyValue = false;

        for (MeasurementInputDependency dependency : dependencies) {
            InputMetadata inputMetadata = inputMetadataById.get(dependency.inputId());
            if (inputMetadata == null || !inputMetadata.isActiveAt(quarter)) {
                continue;
            }
            active++;
            Optional<InputAggregate15m> aggregate = get(byInputAndTime, dependency.inputId(), quarter);
            if (aggregate.isEmpty()) {
                missing++;
                interpolatedOrMissing++;
                continue;
            }
            InputAggregate15m input = aggregate.get();
            if (input.interpolated()) {
                interpolatedOrMissing++;
            }
            value = value.add(input.value().multiply(dependency.signedFactor(), MC), MC);
            anyValue = true;
        }

        BigDecimal maybeValue = anyValue ? value : null;
        BigDecimal incompleteQuality = QualityCalculator.percent(active - missing, active);
        BigDecimal interpolatedQuality = QualityCalculator.percent(active - interpolatedOrMissing, active);
        return new BucketValueQuality(active, maybeValue, interpolatedQuality, incompleteQuality);
    }

    private static Optional<InputAggregate15m> get(Map<Long, Map<Instant, InputAggregate15m>> byInputAndTime, long inputId, Instant readTime) {
        return Optional.ofNullable(byInputAndTime.get(inputId)).map(m -> m.get(readTime));
    }

    private static Map<Long, Map<Instant, InputAggregate15m>> index(List<InputAggregate15m> inputAggregates) {
        Map<Long, Map<Instant, InputAggregate15m>> result = new HashMap<>();
        inputAggregates.stream()
                .sorted(Comparator.comparing(InputAggregate15m::readTimeUtc))
                .forEach(a -> result.computeIfAbsent(a.inputId(), ignored -> new HashMap<>()).put(a.readTimeUtc(), a));
        return result;
    }

    private record BucketValueQuality(
            long activeInputCount,
            BigDecimal value,
            BigDecimal valueInterpolatedQualityPercent,
            BigDecimal valueIncompleteQualityPercent
    ) {
    }
}
