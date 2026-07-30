package com.metering.platform.clickhouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ClickHouseDecimalContractTest {

    @Test
    void padsRepresentableValuesWithoutRounding() {
        assertThat(ClickHouseDecimalContract.metering(new BigDecimal("12.34"), "value"))
                .isEqualTo(new BigDecimal("12.34000000000000000000"));
        assertThat(ClickHouseDecimalContract.qualityPercent(new BigDecimal("33.3333333333"), "quality"))
                .isEqualTo(new BigDecimal("33.3333333333"));
        assertThat(ClickHouseDecimalContract.qualitySum(new BigDecimal("3513600"), "qualitySum"))
                .isEqualTo(new BigDecimal("3513600.0000000000"));
    }

    @Test
    void acceptsTheFullDecimal76Scale20Contract() {
        BigDecimal maximum = new BigDecimal(
                "99999999999999999999999999999999999999999999999999999999.99999999999999999999");

        assertThat(ClickHouseDecimalContract.metering(maximum, "value")).isEqualTo(maximum);
    }

    @Test
    void rejectsOverScaleAndOverPrecisionInsteadOfRounding() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ClickHouseDecimalContract.metering(
                        new BigDecimal("1.000000000000000000001"), "value"))
                .withMessageContaining("scale 21");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ClickHouseDecimalContract.metering(
                        new BigDecimal(
                                "999999999999999999999999999999999999999999999999999999999.00000000000000000000"),
                        "value"))
                .withMessageContaining("precision 77");
    }

    @Test
    void rejectsQualityOutsideZeroToOneHundred() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ClickHouseDecimalContract.qualityPercent(new BigDecimal("-0.1"), "quality"))
                .withMessageContaining("at least 0");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ClickHouseDecimalContract.qualityPercent(new BigDecimal("100.0000000001"), "quality"))
                .withMessageContaining("at most 100");
    }
}
