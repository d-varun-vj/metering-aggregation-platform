package com.metering.platform.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;

public record MeasurementMetadata(
        long clientId,
        long locationId,
        long groupId,
        long measurementId,
        MeasurementKind kind,
        MetricBehaviour behaviour,
        ZoneId timeZone,
        Instant startDateInclusiveUtc,
        Instant endDateInclusiveUtc,
        boolean active
) {
    public MeasurementMetadata {
        Objects.requireNonNull(kind, "kind is required");
        Objects.requireNonNull(behaviour, "behaviour is required");
        Objects.requireNonNull(timeZone, "timeZone is required");
    }

    public boolean isActiveAt(Instant timestamp) {
        if (!active) {
            return false;
        }
        if (startDateInclusiveUtc != null && timestamp.isBefore(startDateInclusiveUtc)) {
            return false;
        }
        return endDateInclusiveUtc == null || !timestamp.isAfter(endDateInclusiveUtc);
    }
}
