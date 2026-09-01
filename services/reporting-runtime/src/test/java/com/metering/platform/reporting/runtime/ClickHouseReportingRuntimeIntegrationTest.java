package com.metering.platform.reporting.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.testcontainers.clickhouse.ClickHouseContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class ClickHouseReportingRuntimeIntegrationTest {

    @Container
    private static final ClickHouseContainer CLICKHOUSE = new ClickHouseContainer(
            DockerImageName.parse("clickhouse/clickhouse-server:26.4.4.38"))
            .withDatabaseName("reporting_runtime")
            .withUsername("runtime_user")
            .withPassword("runtime_password");

    @Test
    void reportsHealthyReadAndWritePoolsAgainstPinnedClickHouse() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                CLICKHOUSE.getJdbcUrl(),
                CLICKHOUSE.getUsername(),
                CLICKHOUSE.getPassword());
             Statement statement = connection.createStatement()) {
            assertThat(statement.execute("SELECT 1")).isTrue();
        }

        try (ClickHouseReportingRuntime runtime = new ClickHouseReportingRuntime(configuration())) {
            ClickHouseReportingRuntimeHealth health = runtime.healthCheck();

            assertThat(health.readPool().failureMessage()).isEmpty();
            assertThat(health.writePool().failureMessage()).isEmpty();
            assertThat(health.healthy()).isTrue();
            assertThat(runtime.readPoolMetrics().poolName()).isEqualTo("clickhouse-runtime-read");
            assertThat(runtime.writePoolMetrics().poolName()).isEqualTo("clickhouse-runtime-write");
            assertThat(runtime.readPoolMetrics().totalConnections()).isGreaterThanOrEqualTo(1);
            assertThat(runtime.writePoolMetrics().totalConnections()).isGreaterThanOrEqualTo(1);
        }
    }

    private static ReportingRuntimeConfiguration configuration() {
        return new ReportingRuntimeConfiguration(
                pool("clickhouse-runtime-read"),
                pool("clickhouse-runtime-write")
        );
    }

    private static ClickHousePoolConfiguration pool(String name) {
        return new ClickHousePoolConfiguration(
                CLICKHOUSE.getJdbcUrl(),
                CLICKHOUSE.getUsername(),
                CLICKHOUSE.getPassword(),
                name,
                2,
                0,
                Duration.ofSeconds(5),
                Duration.ofSeconds(2),
                Duration.ofSeconds(10),
                Duration.ofSeconds(30),
                null
        );
    }
}
