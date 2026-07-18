package com.metering.platform.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public record CanonicalInputReading(
        String eventId,
        String idempotencyKey,
        long clientId,
        Long physicalLocationId,
        Long physicalGroupId,
        Long deviceId,
        Long subdeviceId,
        long inputId,
        Instant readTimeUtc,
        Instant ingestionTimeUtc,
        BigDecimal value,
        String unit,
        SourceType sourceType,
        String providerId,
        String connectorInstanceId,
        String sourceRecordId,
        String operation
) {
    public CanonicalInputReading {
        Objects.requireNonNull(readTimeUtc, "readTimeUtc is required");
        Objects.requireNonNull(value, "value is required");
        Objects.requireNonNull(unit, "unit is required");
        Objects.requireNonNull(sourceType, "sourceType is required");
    }
}
