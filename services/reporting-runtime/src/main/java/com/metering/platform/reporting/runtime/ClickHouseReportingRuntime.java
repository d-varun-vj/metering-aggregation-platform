package com.metering.platform.reporting.runtime;

import com.metering.platform.clickhouse.ClickHouseAggregateWriter;
import com.metering.platform.clickhouse.ClickHouseReportingBoundary;
import com.metering.platform.clickhouse.DataSourceConnectionProvider;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ClickHouseReportingRuntime implements AutoCloseable {

    private final HikariDataSource readDataSource;
    private final HikariDataSource writeDataSource;
    private final ClickHouseReportingBoundary reportingBoundary;
    private final ClickHouseAggregateWriter aggregateWriter;
    private final AtomicBoolean closed = new AtomicBoolean();

    public ClickHouseReportingRuntime(ReportingRuntimeConfiguration configuration) {
        Objects.requireNonNull(configuration, "configuration is required");
        this.readDataSource = createDataSource(configuration.readPool());
        this.writeDataSource = createDataSource(configuration.writePool());
        this.reportingBoundary = new ClickHouseReportingBoundary(
                new DataSourceConnectionProvider(readDataSource)
        );
        this.aggregateWriter = new ClickHouseAggregateWriter(
                new DataSourceConnectionProvider(writeDataSource)
        );
    }

    public ClickHouseReportingBoundary reportingBoundary() {
        requireOpen();
        return reportingBoundary;
    }

    public ClickHouseAggregateWriter aggregateWriter() {
        requireOpen();
        return aggregateWriter;
    }

    public ClickHouseReportingRuntimeHealth healthCheck() {
        requireOpen();
        return new ClickHouseReportingRuntimeHealth(
                healthCheck(readDataSource),
                healthCheck(writeDataSource)
        );
    }

    public ClickHousePoolMetrics readPoolMetrics() {
        requireOpen();
        return metrics(readDataSource);
    }

    public ClickHousePoolMetrics writePoolMetrics() {
        requireOpen();
        return metrics(writeDataSource);
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            writeDataSource.close();
            readDataSource.close();
        }
    }

    HikariDataSource readDataSource() {
        return readDataSource;
    }

    HikariDataSource writeDataSource() {
        return writeDataSource;
    }

    private static HikariDataSource createDataSource(ClickHousePoolConfiguration configuration) {
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(configuration.jdbcUrl());
        hikari.setUsername(configuration.username());
        hikari.setPassword(configuration.password());
        hikari.setPoolName(configuration.poolName());
        hikari.setMaximumPoolSize(configuration.maximumPoolSize());
        hikari.setMinimumIdle(configuration.minimumIdle());
        hikari.setConnectionTimeout(configuration.connectionTimeout().toMillis());
        hikari.setValidationTimeout(configuration.validationTimeout().toMillis());
        hikari.setIdleTimeout(configuration.idleTimeout().toMillis());
        hikari.setMaxLifetime(configuration.maximumLifetime().toMillis());
        hikari.setInitializationFailTimeout(-1);
        if (configuration.connectionTestQuery() != null) {
            hikari.setConnectionTestQuery(configuration.connectionTestQuery());
        }
        return new HikariDataSource(hikari);
    }

    private static ClickHousePoolHealth healthCheck(HikariDataSource dataSource) {
        ClickHousePoolMetrics metrics = metrics(dataSource);
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("SELECT 1");
            return new ClickHousePoolHealth(metrics, Optional.empty());
        } catch (SQLException exception) {
            return new ClickHousePoolHealth(metrics, Optional.ofNullable(exception.getMessage()));
        }
    }

    private static ClickHousePoolMetrics metrics(HikariDataSource dataSource) {
        HikariPoolMXBean pool = dataSource.getHikariPoolMXBean();
        return new ClickHousePoolMetrics(
                dataSource.getPoolName(),
                pool.getActiveConnections(),
                pool.getIdleConnections(),
                pool.getTotalConnections(),
                pool.getThreadsAwaitingConnection()
        );
    }

    private void requireOpen() {
        if (closed.get()) {
            throw new IllegalStateException("Reporting runtime is closed");
        }
    }
}
