package com.metering.platform.quality;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class QualityCalculatorTest {
    @Test
    void calculatesPercentageQuality() {
        assertThat(QualityCalculator.percent(95, 100)).isEqualByComparingTo(new BigDecimal("95.00"));
        assertThat(QualityCalculator.percent(90, 96)).isEqualByComparingTo(new BigDecimal("93.75"));
    }

    @Test
    void returnsZeroWhenThereIsNoDenominator() {
        assertThat(QualityCalculator.percent(1, 0)).isEqualByComparingTo(new BigDecimal("0.00"));
    }

    @Test
    void returnsMinimumQuality() {
        assertThat(QualityCalculator.min(
                new BigDecimal("100.00"),
                new BigDecimal("95.00"),
                new BigDecimal("87.50"),
                new BigDecimal("99.00")
        )).isEqualByComparingTo(new BigDecimal("87.50"));
    }
}
