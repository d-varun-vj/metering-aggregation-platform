package com.metering.platform.reporting.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportingRuntimeConfigurationTest {

    @Test
    void readsSeparatePoolSettingsAndFallsBackToReadConnectionDetailsForWrites() {
        ReportingRuntimeConfiguration configuration = ReportingRuntimeConfiguration.fromEnvironment(Map.of(
                "REPORTING_CLICKHOUSE_READ_JDBC_URL", "jdbc:clickhouse:https://read.example:8443/default?ssl=true",
                "REPORTING_CLICKHOUSE_READ_USERNAME", "reader",
                "REPORTING_CLICKHOUSE_READ_PASSWORD", "read-secret",
                "REPORTING_CLICKHOUSE_READ_MAXIMUM_POOL_SIZE", "12",
                "REPORTING_CLICKHOUSE_READ_VALIDATION_TIMEOUT_MS", "1000",
                "REPORTING_CLICKHOUSE_READ_CONNECTION_TIMEOUT_MS", "3000",
                "REPORTING_CLICKHOUSE_WRITE_POOL_NAME", "writes",
                "REPORTING_CLICKHOUSE_WRITE_MAXIMUM_POOL_SIZE", "4"
        ));

        assertThat(configuration.readPool().poolName()).isEqualTo("clickhouse-read");
        assertThat(configuration.readPool().maximumPoolSize()).isEqualTo(12);
        assertThat(configuration.writePool().jdbcUrl()).isEqualTo(configuration.readPool().jdbcUrl());
        assertThat(configuration.writePool().username()).isEqualTo("reader");
        assertThat(configuration.writePool().poolName()).isEqualTo("writes");
        assertThat(configuration.writePool().maximumPoolSize()).isEqualTo(4);
    }

    @Test
    void rejectsInvalidPoolTimingBeforeStartingTheRuntime() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ClickHousePoolConfiguration(
                "jdbc:clickhouse:http://localhost:8123/default",
                "default",
                "",
                "invalid",
                1,
                0,
                Duration.ofMillis(500),
                Duration.ofMillis(500),
                Duration.ofSeconds(10),
                Duration.ofSeconds(30),
                null
        )).withMessage("validationTimeout must be less than connectionTimeout");
    }

    @Test
    void rejectsMissingRequiredReadConnectionEnvironment() {
        assertThatIllegalArgumentException().isThrownBy(() -> ReportingRuntimeConfiguration.fromEnvironment(Map.of()))
                .withMessage("REPORTING_CLICKHOUSE_READ_JDBC_URL is required");
    }
}
