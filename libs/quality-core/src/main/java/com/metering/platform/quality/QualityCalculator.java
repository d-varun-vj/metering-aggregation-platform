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
        return minAtScale(2, values);
    }

    public static BigDecimal percentFromSum(BigDecimal qualitySum, long denominator, int scale) {
        Objects.requireNonNull(qualitySum, "qualitySum is required");
        if (scale < 0) {
            throw new IllegalArgumentException("scale must be non-negative");
        }
        if (denominator <= 0 || qualitySum.signum() <= 0) {
            return ZERO.setScale(scale, RoundingMode.HALF_UP);
        }
        BigDecimal result = qualitySum.divide(
                BigDecimal.valueOf(denominator), scale, RoundingMode.HALF_UP
        );
        if (result.compareTo(HUNDRED) > 0) {
            return HUNDRED.setScale(scale, RoundingMode.HALF_UP);
        }
        return result;
    }

    public static BigDecimal minAtScale(int scale, BigDecimal... values) {
        if (scale < 0) {
            throw new IllegalArgumentException("scale must be non-negative");
        }
        return Arrays.stream(values)
                .filter(Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(ZERO)
                .setScale(scale, RoundingMode.HALF_UP);
    }
}
