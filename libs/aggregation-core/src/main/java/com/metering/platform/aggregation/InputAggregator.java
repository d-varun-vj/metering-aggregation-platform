package com.metering.platform.aggregation;

import com.metering.platform.domain.CanonicalInputReading;
import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.InputMetadata;
import com.metering.platform.domain.MetricBehaviour;
import com.metering.platform.time.QuarterTimeBuckets;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class InputAggregator {
    private static final MathContext MC = new MathContext(18, RoundingMode.HALF_UP);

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

        List<CanonicalInputReading> sorted = readings.stream()
                .filter(r -> r.clientId() == input.clientId())
                .filter(r -> r.inputId() == input.inputId())
                .sorted(Comparator.comparing(CanonicalInputReading::readTimeUtc))
                .toList();

        if (input.behaviour() == MetricBehaviour.INCREMENTAL) {
            return aggregateIncremental(input, sorted, fromInclusive, toInclusive);
        }
        return aggregateNonIncremental(input, sorted, fromInclusive, toInclusive);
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
            CanonicalInputReading previous = previousAtOrBefore(sorted, quarter);
            CanonicalInputReading next = nextAtOrAfter(sorted, quarter);
            if (previous == null || next == null) {
                continue;
            }
            BigDecimal baseValue = interpolate(previous, next, quarter).multiply(input.multiplicand(), MC);
            BigDecimal finalValue = baseValue.add(input.initialValue(), MC);
            boolean interpolated = isInterpolationGap(input, previous.readTimeUtc(), next.readTimeUtc());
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
            BigDecimal baseValue = candidate.value().multiply(input.multiplicand(), MC);
            BigDecimal finalValue = baseValue.add(input.initialValue(), MC);
            result.add(new InputAggregate15m(
                    input.clientId(), input.inputId(), quarter, baseValue, input.initialValue(), finalValue, false
            ));
        }
        return result;
    }

    private static CanonicalInputReading previousAtOrBefore(List<CanonicalInputReading> sorted, Instant timestamp) {
        CanonicalInputReading previous = null;
        for (CanonicalInputReading reading : sorted) {
            if (reading.readTimeUtc().isAfter(timestamp)) {
                break;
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
            return previous.value();
        }
        BigDecimal previousValue = previous.value();
        BigDecimal nextValue = next.value();
        BigDecimal totalSeconds = BigDecimal.valueOf(Duration.between(previous.readTimeUtc(), next.readTimeUtc()).toMillis())
                .divide(BigDecimal.valueOf(1000), MC);
        BigDecimal elapsedSeconds = BigDecimal.valueOf(Duration.between(previous.readTimeUtc(), target).toMillis())
                .divide(BigDecimal.valueOf(1000), MC);
        BigDecimal ratio = elapsedSeconds.divide(totalSeconds, MC);
        return previousValue.add(nextValue.subtract(previousValue, MC).multiply(ratio, MC), MC);
    }

    private static boolean isInterpolationGap(InputMetadata input, Instant previous, Instant next) {
        long gapSeconds = Duration.between(previous, next).abs().getSeconds();
        double allowedGapSeconds = input.expectedIntervalSeconds() * 1.5d;
        return gapSeconds > allowedGapSeconds;
    }
}
