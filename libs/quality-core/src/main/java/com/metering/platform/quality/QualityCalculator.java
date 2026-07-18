package com.metering.platform.quality;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Objects;

public final class QualityCalculator {
    public static final BigDecimal ZERO = new BigDecimal("0.00");
    public static final BigDecimal HUNDRED = new BigDecimal("100.00");

    private QualityCalculator() {
    }

    public static BigDecimal percent(long goodCount, long totalCount) {
        if (totalCount <= 0) {
            return ZERO;
        }
        if (goodCount <= 0) {
            return ZERO;
        }
        return BigDecimal.valueOf(goodCount)
                .multiply(HUNDRED)
                .divide(BigDecimal.valueOf(totalCount), 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal min(BigDecimal... values) {
        return Arrays.stream(values)
                .filter(Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
