package com.metering.platform.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class ClickHouseRollupQualityPrecisionTest {

    private static final String MEASUREMENT_15M_DDL = "measurement_aggregate_15m_current.sql";

    private static final List<String> ROLLUP_DDL_FILES = List.of(
            "measurement_aggregate_hourly_current.sql",
            "measurement_aggregate_daily_current.sql",
            "measurement_aggregate_monthly_current.sql",
            "measurement_aggregate_yearly_current.sql");

    private static final List<String> QUALITY_PERCENT_COLUMNS = List.of(
            "value_incomplete_quality_percent",
            "value_interpolated_quality_percent",
            "consumption_incomplete_quality_percent",
            "consumption_interpolated_quality_percent",
            "quality_percent");

    @Test
    void preservesScaleTenRollupQualityPercentages() throws IOException {
        for (String ddlFile : ROLLUP_DDL_FILES) {
            String ddl = loadDdl(ddlFile);

            for (String column : QUALITY_PERCENT_COLUMNS) {
                assertThat(columnDefinition(ddl, column))
                        .as("%s precision in %s", column, ddlFile)
                        .isEqualTo(column + " Decimal(13, 10),");
            }

            assertThat(ddl)
                    .as("obsolete two-decimal quality storage in %s", ddlFile)
                    .doesNotContain("quality_percent Decimal(5, 2)");
        }
    }

    @Test
    void preservesScaleTenQuarterQualityAndRollupSums() throws IOException {
        String quarterDdl = loadDdl(MEASUREMENT_15M_DDL);
        for (String column : QUALITY_PERCENT_COLUMNS) {
            assertThat(columnDefinition(quarterDdl, column))
                    .as("%s precision in %s", column, MEASUREMENT_15M_DDL)
                    .isEqualTo(column + " Decimal(13, 10),");
        }

        for (String ddlFile : ROLLUP_DDL_FILES) {
            String ddl = loadDdl(ddlFile);
            for (String column : List.of(
                    "value_incomplete_quality_sum",
                    "value_interpolated_quality_sum",
                    "consumption_incomplete_quality_sum",
                    "consumption_interpolated_quality_sum"
            )) {
                assertThat(columnDefinition(ddl, column))
                        .as("%s precision in %s", column, ddlFile)
                        .isEqualTo(column + " Decimal(18, 10),");
            }
        }
    }

    private String columnDefinition(String ddl, String column) {
        return ddl.lines()
                .map(String::strip)
                .filter(line -> line.startsWith(column + " "))
                .findFirst()
                .orElse(null);
    }

    private String loadDdl(String ddlFile) throws IOException {
        String resource = "/clickhouse/ddl/" + ddlFile;
        try (InputStream stream = getClass().getResourceAsStream(resource)) {
            assertThat(stream).as("test resource %s", resource).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
