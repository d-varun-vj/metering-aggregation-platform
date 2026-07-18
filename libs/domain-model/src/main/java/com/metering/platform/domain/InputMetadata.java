package com.metering.platform.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public record InputMetadata(
        long clientId,
        Long physicalLocationId,
        Long physicalGroupId,
        Long deviceId,
        Long subdeviceId,
        long inputId,
        String unit,
        MetricBehaviour behaviour,
        long expectedIntervalSeconds,
        BigDecimal initialValue,
        BigDecimal multiplicand,
        Instant startDateInclusiveUtc,
        Instant endDateInclusiveUtc,
        boolean active
) {
    public InputMetadata {
        Objects.requireNonNull(unit, "unit is required");
        Objects.requireNonNull(behaviour, "behaviour is required");
        if (expectedIntervalSeconds <= 0) {
            expectedIntervalSeconds = 15 * 60;
        }
        if (initialValue == null) {
            initialValue = BigDecimal.ZERO;
        }
        if (multiplicand == null) {
            multiplicand = BigDecimal.ONE;
        }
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
