package com.metering.platform.aggregation;

import com.metering.platform.domain.AggregationGranularity;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementMetadata;
import com.metering.platform.domain.MeasurementRollupAggregate;
import com.metering.platform.quality.QualityCalculator;
import com.metering.platform.time.QuarterTimeBuckets;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

public final class MeasurementRollupAggregator {
    private static final int LEGACY_CALCULATION_SCALE = 10;

    public List<MeasurementRollupAggregate> aggregate(
            MeasurementMetadata measurement,
            AggregationGranularity granularity,
            List<MeasurementAggregate15m> source,
            Instant fromInclusive,
            Instant toInclusive
    ) {
        Objects.requireNonNull(measurement, "measurement is required");
        Objects.requireNonNull(granularity, "granularity is required");
        Objects.requireNonNull(source, "source is required");
        Objects.requireNonNull(fromInclusive, "fromInclusive is required");
        Objects.requireNonNull(toInclusive, "toInclusive is required");
        if (toInclusive.isBefore(fromInclusive)) {
            throw new IllegalArgumentException("toInclusive must be >= fromInclusive");
        }

        List<MeasurementAggregate15m> rows = source.stream()
                .filter(row -> row.clientId() == measurement.clientId())
                .filter(row -> row.measurementId() == measurement.measurementId())
                .filter(row -> !row.readTimeUtc().isBefore(fromInclusive))
                .filter(row -> !row.readTimeUtc().isAfter(toInclusive))
                .sorted(Comparator.comparing(MeasurementAggregate15m::readTimeUtc))
                .toList();

        Map<Instant, BucketRows> buckets = new TreeMap<>();
        for (MeasurementAggregate15m row : rows) {
            BucketBoundaries boundaries = boundaries(
                    row.readTimeUtc(), granularity, measurement.timeZone()
            );
            buckets.computeIfAbsent(
                    boundaries.startUtc(), ignored -> new BucketRows(boundaries)
            ).rows().add(row);
        }

        return buckets.values().stream()
                .map(bucket -> rollup(measurement, granularity, bucket))
                .toList();
    }

    private static MeasurementRollupAggregate rollup(
            MeasurementMetadata measurement,
            AggregationGranularity granularity,
            BucketRows bucket
    ) {
        List<MeasurementAggregate15m> rows = bucket.rows();
        long valuesCount = rows.size();
        long qualityDenominator = bucket.boundaries().expected15mPoints();

        BigDecimal consumption = null;
        BigDecimal minConsumption = null;
        BigDecimal maxConsumption = null;
        for (MeasurementAggregate15m row : rows) {
            BigDecimal rowConsumption = row.consumption();
            if (rowConsumption == null) {
                continue;
            }
            consumption = consumption == null ? rowConsumption : consumption.add(rowConsumption);
            minConsumption = minConsumption == null
                    ? rowConsumption
                    : minConsumption.min(rowConsumption);
            maxConsumption = maxConsumption == null
                    ? rowConsumption
                    : maxConsumption.max(rowConsumption);
        }
        BigDecimal avgConsumption = consumption == null
                ? null
                : consumption.divide(
                        BigDecimal.valueOf(valuesCount),
                        LEGACY_CALCULATION_SCALE,
                        RoundingMode.HALF_UP
                );
        consumption = legacyVisibleValue(consumption);
        minConsumption = legacyVisibleValue(minConsumption);
        maxConsumption = legacyVisibleValue(maxConsumption);

        BigDecimal valueIncompleteQualitySum = sumQuality(
                rows, MeasurementAggregate15m::valueIncompleteQualityPercent
        );
        BigDecimal valueInterpolatedQualitySum = sumQuality(
                rows, MeasurementAggregate15m::valueInterpolatedQualityPercent
        );
        BigDecimal consumptionIncompleteQualitySum = sumQuality(
                rows, MeasurementAggregate15m::consumptionIncompleteQualityPercent
        );
        BigDecimal consumptionInterpolatedQualitySum = sumQuality(
                rows, MeasurementAggregate15m::consumptionInterpolatedQualityPercent
        );

        BigDecimal valueIncompleteQualityPercent = QualityCalculator.percentFromSum(
                legacyVisibleQualityNumerator(valueIncompleteQualitySum, granularity),
                qualityDenominator,
                LEGACY_CALCULATION_SCALE
        );
        BigDecimal valueInterpolatedQualityPercent = QualityCalculator.percentFromSum(
                legacyVisibleQualityNumerator(valueInterpolatedQualitySum, granularity),
                qualityDenominator,
                LEGACY_CALCULATION_SCALE
        );
        BigDecimal consumptionIncompleteQualityPercent = QualityCalculator.percentFromSum(
                legacyVisibleQualityNumerator(consumptionIncompleteQualitySum, granularity),
                qualityDenominator,
                LEGACY_CALCULATION_SCALE
        );
        BigDecimal consumptionInterpolatedQualityPercent = QualityCalculator.percentFromSum(
                legacyVisibleQualityNumerator(consumptionInterpolatedQualitySum, granularity),
                qualityDenominator,
                LEGACY_CALCULATION_SCALE
        );
        BigDecimal qualityPercent = QualityCalculator.minAtScale(
                LEGACY_CALCULATION_SCALE,
                valueInterpolatedQualityPercent,
                valueIncompleteQualityPercent,
                consumptionInterpolatedQualityPercent,
                consumptionIncompleteQualityPercent
        );

        BucketBoundaries boundaries = bucket.boundaries();
        MeasurementAggregate15m first = rows.get(0);
        return new MeasurementRollupAggregate(
                measurement.clientId(),
                measurement.locationId(),
                measurement.groupId(),
                measurement.measurementId(),
                granularity,
                boundaries.startUtc(),
                boundaries.endUtc(),
                boundaries.startLocal(),
                boundaries.endLocal(),
                measurement.timeZone(),
                first.value(),
                consumption,
                legacyVisibleValue(first.consumption()),
                minConsumption,
                maxConsumption,
                avgConsumption,
                valuesCount,
                boundaries.expected15mPoints(),
                valueIncompleteQualitySum,
                valueInterpolatedQualitySum,
                consumptionIncompleteQualitySum,
                consumptionInterpolatedQualitySum,
                valueIncompleteQualityPercent,
                valueInterpolatedQualityPercent,
                consumptionIncompleteQualityPercent,
                consumptionInterpolatedQualityPercent,
                qualityPercent
        );
    }

    private static BigDecimal sumQuality(
            List<MeasurementAggregate15m> rows,
            java.util.function.Function<MeasurementAggregate15m, BigDecimal> quality
    ) {
        return rows.stream()
                .map(quality)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(LEGACY_CALCULATION_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal legacyVisibleValue(BigDecimal value) {
        return value == null ? null : value.setScale(LEGACY_CALCULATION_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal legacyVisibleQualityNumerator(
            BigDecimal percentageSum,
            AggregationGranularity granularity
    ) {
        if (granularity == AggregationGranularity.HOURLY) {
            return percentageSum;
        }
        return percentageSum.movePointLeft(2)
                .setScale(0, RoundingMode.DOWN)
                .movePointRight(2);
    }

    private static BucketBoundaries boundaries(
            Instant readTimeUtc,
            AggregationGranularity granularity,
            ZoneId timeZone
    ) {
        ZonedDateTime readTime = readTimeUtc.atZone(timeZone);
        ZonedDateTime start;
        ZonedDateTime end;

        switch (granularity) {
            case HOURLY -> {
                start = readTime.truncatedTo(ChronoUnit.HOURS);
                end = start.plusHours(1);
            }
            case DAILY -> {
                LocalDate day = readTime.toLocalDate();
                start = day.atStartOfDay(timeZone);
                end = day.plusDays(1).atStartOfDay(timeZone);
            }
            case MONTHLY -> {
                YearMonth month = YearMonth.from(readTime);
                start = month.atDay(1).atStartOfDay(timeZone);
                end = month.plusMonths(1).atDay(1).atStartOfDay(timeZone);
            }
            case YEARLY -> {
                Year year = Year.from(readTime);
                start = year.atDay(1).atStartOfDay(timeZone);
                end = year.plusYears(1).atDay(1).atStartOfDay(timeZone);
            }
            default -> throw new IllegalStateException("Unsupported granularity: " + granularity);
        }

        return new BucketBoundaries(
                start.toInstant(),
                end.toInstant(),
                start.toLocalDateTime(),
                end.toLocalDateTime(),
                ChronoUnit.MINUTES.between(start.toInstant(), end.toInstant())
                        / QuarterTimeBuckets.QUARTER_MINUTES
        );
    }

    private record BucketBoundaries(
            Instant startUtc,
            Instant endUtc,
            LocalDateTime startLocal,
            LocalDateTime endLocal,
            long expected15mPoints
    ) {
    }

    private record BucketRows(
            BucketBoundaries boundaries,
            List<MeasurementAggregate15m> rows
    ) {
        private BucketRows(BucketBoundaries boundaries) {
            this(boundaries, new ArrayList<>());
        }
    }
}
