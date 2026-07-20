package com.metering.platform.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

public record MeasurementRollupAggregate(
        long clientId,
        long locationId,
        long groupId,
        long measurementId,
        AggregationGranularity granularity,
        Instant bucketStartUtc,
        Instant bucketEndUtc,
        LocalDateTime bucketStartLocal,
        LocalDateTime bucketEndLocal,
        ZoneId timeZone,
        BigDecimal value,
        BigDecimal consumption,
        BigDecimal minConsumptionByReadTime,
        BigDecimal minConsumption,
        BigDecimal maxConsumption,
        BigDecimal avgConsumption,
        long valuesCount,
        long expected15mPoints,
        BigDecimal valueIncompleteQualitySum,
        BigDecimal valueInterpolatedQualitySum,
        BigDecimal consumptionIncompleteQualitySum,
        BigDecimal consumptionInterpolatedQualitySum,
        BigDecimal valueIncompleteQualityPercent,
        BigDecimal valueInterpolatedQualityPercent,
        BigDecimal consumptionIncompleteQualityPercent,
        BigDecimal consumptionInterpolatedQualityPercent,
        BigDecimal qualityPercent
) {
    public MeasurementRollupAggregate {
        Objects.requireNonNull(granularity, "granularity is required");
        Objects.requireNonNull(bucketStartUtc, "bucketStartUtc is required");
        Objects.requireNonNull(bucketEndUtc, "bucketEndUtc is required");
        Objects.requireNonNull(bucketStartLocal, "bucketStartLocal is required");
        Objects.requireNonNull(bucketEndLocal, "bucketEndLocal is required");
        Objects.requireNonNull(timeZone, "timeZone is required");
        Objects.requireNonNull(valueIncompleteQualitySum, "valueIncompleteQualitySum is required");
        Objects.requireNonNull(valueInterpolatedQualitySum, "valueInterpolatedQualitySum is required");
        Objects.requireNonNull(consumptionIncompleteQualitySum, "consumptionIncompleteQualitySum is required");
        Objects.requireNonNull(consumptionInterpolatedQualitySum, "consumptionInterpolatedQualitySum is required");
        Objects.requireNonNull(valueIncompleteQualityPercent, "valueIncompleteQualityPercent is required");
        Objects.requireNonNull(valueInterpolatedQualityPercent, "valueInterpolatedQualityPercent is required");
        Objects.requireNonNull(consumptionIncompleteQualityPercent, "consumptionIncompleteQualityPercent is required");
        Objects.requireNonNull(consumptionInterpolatedQualityPercent, "consumptionInterpolatedQualityPercent is required");
        Objects.requireNonNull(qualityPercent, "qualityPercent is required");
        if (valuesCount <= 0) {
            throw new IllegalArgumentException("valuesCount must be positive");
        }
        if (expected15mPoints <= 0) {
            throw new IllegalArgumentException("expected15mPoints must be positive");
        }
    }
}
