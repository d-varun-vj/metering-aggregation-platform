package com.metering.platform.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

public record MeasurementAggregate15m(
        long clientId,
        long locationId,
        long groupId,
        long measurementId,
        Instant readTimeUtc,
        LocalDateTime readTimeLocal,
        ZoneId timeZone,
        BigDecimal value,
        BigDecimal consumption,
        BigDecimal valueInterpolatedQualityPercent,
        BigDecimal valueIncompleteQualityPercent,
        BigDecimal consumptionInterpolatedQualityPercent,
        BigDecimal consumptionIncompleteQualityPercent,
        BigDecimal qualityPercent
) {
    public MeasurementAggregate15m {
        Objects.requireNonNull(readTimeUtc, "readTimeUtc is required");
        Objects.requireNonNull(readTimeLocal, "readTimeLocal is required");
        Objects.requireNonNull(timeZone, "timeZone is required");
    }
}
