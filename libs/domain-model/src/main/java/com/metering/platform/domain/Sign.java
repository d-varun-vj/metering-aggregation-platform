package com.metering.platform.domain;

import java.math.BigDecimal;

public enum Sign {
    PLUS(BigDecimal.ONE),
    MINUS(BigDecimal.ONE.negate());

    private final BigDecimal multiplier;

    Sign(BigDecimal multiplier) {
        this.multiplier = multiplier;
    }

    public BigDecimal multiplier() {
        return multiplier;
    }
}
