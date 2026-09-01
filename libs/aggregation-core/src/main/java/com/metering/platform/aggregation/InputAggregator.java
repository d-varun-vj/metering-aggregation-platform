package com.metering.platform.aggregation;

import com.metering.platform.domain.CanonicalInputReading;
import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.InputMetadata;
import com.metering.platform.domain.MetricBehaviour;
import com.metering.platform.time.QuarterTimeBuckets;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class InputAggregator {
    private static final int LEGACY_VALUE_SCALE = 10;

    public List<InputAggregate15m> aggregate(
            InputMetadata input,
            List<CanonicalInputReading> readings,
            Instant fromInclusive,
            Instant toInclusive
    ) {
        Objects.requireNonNull(input, "input is required");
        Objects.requireNonNull(readings, "readings is required");
        Objects.requireNonNull(fromInclusive, "fromInclusive is required");
        Objects.requireNonNull(toInclusive, "toInclusive is required");

        List<CanonicalInputReading> sorted = normalizeReadings(readings.stream()
                .filter(r -> r.clientId() == input.clientId())
                .filter(r -> r.inputId() == input.inputId())
                .sorted(Comparator.comparing(CanonicalInputReading::readTimeUtc))
                .toList());

        if (sorted.size() == 1) {
            return aggregateSingle(input, sorted.get(0), fromInclusive, toInclusive);
        }

        if (input.behaviour() == MetricBehaviour.INCREMENTAL) {
            return aggregateIncremental(input, sorted, fromInclusive, toInclusive);
        }
        return aggregateNonIncremental(input, sorted, fromInclusive, toInclusive);
    }

    private List<InputAggregate15m> aggregateSingle(
            InputMetadata input,
            CanonicalInputReading reading,
            Instant fromInclusive,
            Instant toInclusive
    ) {
        List<InputAggregate15m> result = new ArrayList<>();
        for (Instant quarter : QuarterTimeBuckets.inclusiveQuarters(fromInclusive, toInclusive)) {
            if (!input.isActiveAt(quarter) || quarter.isAfter(reading.readTimeUtc())) {
                continue;
            }
            long secondsToReading = Duration.between(quarter, reading.readTimeUtc()).abs().getSeconds();
            if (secondsToReading >= QuarterTimeBuckets.QUARTER_MINUTES * 60L) {
                continue;
            }
            BigDecimal finalValue = reading.value().add(input.initialValue());
            result.add(new InputAggregate15m(
                    input.clientId(), input.inputId(), quarter, reading.value(),
                    input.initialValue(), finalValue, false
            ));
        }
        return result;
    }

    private List<CanonicalInputReading> normalizeReadings(List<CanonicalInputReading> sorted) {
        List<CanonicalInputReading> normalized = new ArrayList<>();
        for (CanonicalInputReading reading : sorted) {
            if (normalized.isEmpty()) {
                normalized.add(reading);
                continue;
            }
            CanonicalInputReading previous = normalized.get(normalized.size() - 1);
            if (!previous.readTimeUtc().equals(reading.readTimeUtc())) {
                normalized.add(reading);
                continue;
            }
            if (previous.value().compareTo(reading.value()) != 0) {
                throw new IllegalArgumentException(
                        "Conflicting canonical readings for clientId=" + reading.clientId()
                                + ", inputId=" + reading.inputId()
                                + ", readTimeUtc=" + reading.readTimeUtc()
                );
            }
        }
        return List.copyOf(normalized);
    }

    private List<InputAggregate15m> aggregateIncremental(
            InputMetadata input,
            List<CanonicalInputReading> sorted,
            Instant fromInclusive,
            Instant toInclusive
    ) {
        List<InputAggregate15m> result = new ArrayList<>();
        for (Instant quarter : QuarterTimeBuckets.inclusiveQuarters(fromInclusive, toInclusive)) {
            if (!input.isActiveAt(quarter)) {
                continue;
            }
            CanonicalInputReading previous = previousForLegacySegment(sorted, quarter);
            CanonicalInputReading next = nextAtOrAfter(sorted, quarter);
            if (previous == null || next == null) {
                continue;
            }
            BigDecimal baseValue = interpolate(previous, next, quarter);
            BigDecimal finalValue = baseValue.add(input.initialValue());
            boolean interpolated = isInterpolationGap(
                    input, quarter, previous.readTimeUtc(), next.readTimeUtc()
            );
            result.add(new InputAggregate15m(
                    input.clientId(), input.inputId(), quarter, baseValue, input.initialValue(), finalValue, interpolated
            ));
        }
        return result;
    }

    private List<InputAggregate15m> aggregateNonIncremental(
            InputMetadata input,
            List<CanonicalInputReading> sorted,
            Instant fromInclusive,
            Instant toInclusive
    ) {
        List<InputAggregate15m> result = new ArrayList<>();
        for (Instant quarter : QuarterTimeBuckets.inclusiveQuarters(fromInclusive, toInclusive)) {
            if (!input.isActiveAt(quarter)) {
                continue;
            }
            CanonicalInputReading candidate = nextAtOrAfter(sorted, quarter);
            if (candidate == null) {
                continue;
            }
            long secondsAfterQuarter = Duration.between(quarter, candidate.readTimeUtc()).abs().getSeconds();
            if (secondsAfterQuarter >= QuarterTimeBuckets.QUARTER_MINUTES * 60) {
                continue;
            }
            BigDecimal baseValue = candidate.value();
            BigDecimal finalValue = baseValue.add(input.initialValue());
            result.add(new InputAggregate15m(
                    input.clientId(), input.inputId(), quarter, baseValue, input.initialValue(), finalValue, false
            ));
        }
        return result;
    }

    private static CanonicalInputReading previousForLegacySegment(
            List<CanonicalInputReading> sorted,
            Instant timestamp
    ) {
        CanonicalInputReading previous = null;
        for (CanonicalInputReading reading : sorted) {
            if (reading.readTimeUtc().isAfter(timestamp)) {
                break;
            }
            if (reading.readTimeUtc().equals(timestamp)) {
                return previous == null ? reading : previous;
            }
            previous = reading;
        }
        return previous;
    }

    private static CanonicalInputReading nextAtOrAfter(List<CanonicalInputReading> sorted, Instant timestamp) {
        for (CanonicalInputReading reading : sorted) {
            if (!reading.readTimeUtc().isBefore(timestamp)) {
                return reading;
            }
        }
        return null;
    }

    private static BigDecimal interpolate(CanonicalInputReading previous, CanonicalInputReading next, Instant target) {
        if (previous.readTimeUtc().equals(next.readTimeUtc())) {
            return previous.value().setScale(LEGACY_VALUE_SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal previousValue = previous.value();
        BigDecimal nextValue = next.value();
        long totalSeconds = Duration.between(previous.readTimeUtc(), next.readTimeUtc()).getSeconds();
        long elapsedSeconds = Duration.between(previous.readTimeUtc(), target).getSeconds();
        return nextValue.subtract(previousValue)
                .multiply(BigDecimal.valueOf(elapsedSeconds))
                .divide(BigDecimal.valueOf(totalSeconds), LEGACY_VALUE_SCALE, RoundingMode.HALF_UP)
                .add(previousValue)
                .setScale(LEGACY_VALUE_SCALE, RoundingMode.HALF_UP);
    }

    private static boolean isInterpolationGap(
            InputMetadata input,
            Instant quarter,
            Instant previous,
            Instant next
    ) {
        if (previous.equals(quarter) || next.equals(quarter)) {
            return false;
        }
        long gapSeconds = Duration.between(previous, next).abs().getSeconds();
        long allowedGapSeconds = Math.addExact(
                input.expectedIntervalSeconds(), input.expectedIntervalSeconds() / 2L
        );
        return gapSeconds > allowedGapSeconds;
    }
}
