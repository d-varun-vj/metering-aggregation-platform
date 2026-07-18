package com.metering.platform.domain;

import java.math.BigDecimal;
import java.util.Objects;

public record MeasurementInputDependency(
        long inputId,
        Sign sign,
        BigDecimal factor,
        boolean required
) {
    public MeasurementInputDependency {
        Objects.requireNonNull(sign, "sign is required");
        if (factor == null) {
            factor = BigDecimal.ONE;
        }
    }

    public BigDecimal signedFactor() {
        return factor.multiply(sign.multiplier());
    }
}
