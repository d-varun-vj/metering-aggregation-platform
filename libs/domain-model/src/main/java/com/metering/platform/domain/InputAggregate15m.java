package com.metering.platform.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public record InputAggregate15m(
        long clientId,
        long inputId,
        Instant readTimeUtc,
        BigDecimal baseValue,
        BigDecimal initialValue,
        BigDecimal value,
        boolean interpolated
) {
    public InputAggregate15m {
        Objects.requireNonNull(readTimeUtc, "readTimeUtc is required");
        Objects.requireNonNull(value, "value is required");
        if (initialValue == null) {
            initialValue = BigDecimal.ZERO;
        }
    }
}
