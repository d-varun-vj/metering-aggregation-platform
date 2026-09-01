package com.metering.platform.reporting.runtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ClickHouseReportingRuntimeTest {

    @Test
    void ownsSeparatePoolsAndReportsHealthyConnections() throws Exception {
        try (ClickHouseReportingRuntime runtime = new ClickHouseReportingRuntime(configuration("healthy"))) {
            assertThat(runtime.readDataSource()).isNotSameAs(runtime.writeDataSource());
            assertThat(runtime.healthCheck().healthy()).isTrue();
            assertThat(runtime.readPoolMetrics().poolName()).isEqualTo("healthy-read");
            assertThat(runtime.writePoolMetrics().poolName()).isEqualTo("healthy-write");
            assertThat(runtime.reportingBoundary()).isNotNull();
            assertThat(runtime.aggregateWriter()).isNotNull();
        }
    }

    @Test
    void returnsConnectionsToTheReadPoolForReuse() throws Exception {
        try (ClickHouseReportingRuntime runtime = new ClickHouseReportingRuntime(configuration("reuse"))) {
            runtime.readDataSource().getConnection().close();
            assertThat(runtime.readPoolMetrics().totalConnections()).isEqualTo(1);

            runtime.readDataSource().getConnection().close();
            assertThat(runtime.readPoolMetrics().totalConnections()).isEqualTo(1);
            assertThat(runtime.readPoolMetrics().idleConnections()).isEqualTo(1);
        }
    }

    @Test
    void reportsPoolExhaustionWithoutBorrowingASecondConnection() throws Exception {
        try (ClickHouseReportingRuntime runtime = new ClickHouseReportingRuntime(configuration("exhaustion"));
             Connection heldConnection = runtime.readDataSource().getConnection()) {
            assertThatThrownBy(() -> runtime.readDataSource().getConnection())
                    .hasMessageContaining("Connection is not available");
            assertThat(runtime.readPoolMetrics().totalConnections()).isEqualTo(1);
            assertThat(runtime.readPoolMetrics().awaitingThreads()).isZero();
        }
    }

    @Test
    void closesBothPoolsAndRejectsFurtherRuntimeAccess() {
        ClickHouseReportingRuntime runtime = new ClickHouseReportingRuntime(configuration("closed"));

        runtime.close();

        assertThat(runtime.readDataSource().isClosed()).isTrue();
        assertThat(runtime.writeDataSource().isClosed()).isTrue();
        assertThatIllegalStateException().isThrownBy(runtime::healthCheck)
                .withMessage("Reporting runtime is closed");
        runtime.close();
    }

    private static ReportingRuntimeConfiguration configuration(String name) {
        return new ReportingRuntimeConfiguration(
                pool(name + "-read"),
                pool(name + "-write")
        );
    }

    private static ClickHousePoolConfiguration pool(String name) {
        return new ClickHousePoolConfiguration(
                "jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1",
                "sa",
                "",
                name,
                1,
                0,
                Duration.ofSeconds(2),
                Duration.ofSeconds(1),
                Duration.ofSeconds(10),
                Duration.ofSeconds(30),
                null
        );
    }
}
