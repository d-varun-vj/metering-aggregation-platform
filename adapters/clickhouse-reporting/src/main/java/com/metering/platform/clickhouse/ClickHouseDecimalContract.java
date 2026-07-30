package com.metering.platform.clickhouse;

import java.math.BigDecimal;

public final class ClickHouseDecimalContract {

    public static final int METERING_PRECISION = 76;
    public static final int METERING_SCALE = 20;
    public static final int QUALITY_PERCENT_PRECISION = 13;
    public static final int QUALITY_SCALE = 10;
    public static final int QUALITY_SUM_PRECISION = 18;

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private ClickHouseDecimalContract() {
    }

    public static BigDecimal metering(BigDecimal value, String field) {
        return fit(value, field, METERING_PRECISION, METERING_SCALE, null, null);
    }

    public static BigDecimal nullableMetering(BigDecimal value, String field) {
        return value == null ? null : metering(value, field);
    }

    public static BigDecimal qualityPercent(BigDecimal value, String field) {
        return fit(
                value,
                field,
                QUALITY_PERCENT_PRECISION,
                QUALITY_SCALE,
                ZERO,
                ONE_HUNDRED);
    }

    public static BigDecimal qualitySum(BigDecimal value, String field) {
        return fit(value, field, QUALITY_SUM_PRECISION, QUALITY_SCALE, ZERO, null);
    }

    public static String meteringText(BigDecimal value, String field) {
        return metering(value, field).toPlainString();
    }

    public static String qualityPercentText(BigDecimal value, String field) {
        return qualityPercent(value, field).toPlainString();
    }

    private static BigDecimal fit(
            BigDecimal value,
            String field,
            int precision,
            int scale,
            BigDecimal minimum,
            BigDecimal maximum
    ) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        if (value.scale() > scale) {
            throw new IllegalArgumentException(
                    field + " scale " + value.scale() + " exceeds ClickHouse scale " + scale);
        }
        if (minimum != null && value.compareTo(minimum) < 0) {
            throw new IllegalArgumentException(field + " must be at least " + minimum.toPlainString());
        }
        if (maximum != null && value.compareTo(maximum) > 0) {
            throw new IllegalArgumentException(field + " must be at most " + maximum.toPlainString());
        }

        BigDecimal scaled = value.setScale(scale);
        if (scaled.precision() > precision) {
            throw new IllegalArgumentException(
                    field + " precision " + scaled.precision()
                            + " exceeds ClickHouse precision " + precision);
        }
        return scaled;
    }
}
