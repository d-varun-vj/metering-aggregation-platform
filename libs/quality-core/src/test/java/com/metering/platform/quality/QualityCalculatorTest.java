package com.metering.platform.quality;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class QualityCalculatorTest {
    @Test
    void calculatesPercentageQuality() {
        assertThat(QualityCalculator.percent(95, 100)).isEqualByComparingTo(new BigDecimal("95.00"));
        assertThat(QualityCalculator.percent(90, 96)).isEqualByComparingTo(new BigDecimal("93.75"));
        assertThat(QualityCalculator.percent(2, 3))
                .isEqualTo(new BigDecimal("66.6666666700"));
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

    @Test
    void dividesQualitySumsUsingTheRequestedScaleAndHalfUpRounding() {
        assertThat(QualityCalculator.percentFromSum(new BigDecimal("100"), 3, 10))
                .isEqualTo(new BigDecimal("33.3333333333"));
        assertThat(QualityCalculator.percentFromSum(new BigDecimal("200"), 3, 10))
                .isEqualTo(new BigDecimal("66.6666666667"));
    }

    @Test
    void keepsScaleAwareQualityWithinPercentageBounds() {
        assertThat(QualityCalculator.percentFromSum(new BigDecimal("10000"), 96, 10))
                .isEqualTo(new BigDecimal("100.0000000000"));
        assertThat(QualityCalculator.minAtScale(
                10,
                new BigDecimal("100.0000000000"),
                new BigDecimal("66.6666666667"),
                new BigDecimal("33.3333333333")
        )).isEqualTo(new BigDecimal("33.3333333333"));
    }
}
