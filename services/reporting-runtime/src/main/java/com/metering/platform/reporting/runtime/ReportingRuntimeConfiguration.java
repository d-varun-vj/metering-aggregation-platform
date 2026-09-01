package com.metering.platform.reporting.runtime;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;

public record ReportingRuntimeConfiguration(
        ClickHousePoolConfiguration readPool,
        ClickHousePoolConfiguration writePool
) {

    public ReportingRuntimeConfiguration {
        Objects.requireNonNull(readPool, "readPool is required");
        Objects.requireNonNull(writePool, "writePool is required");
    }

    public static ReportingRuntimeConfiguration fromEnvironment(Map<String, String> environment) {
        Objects.requireNonNull(environment, "environment is required");
        ClickHousePoolConfiguration readPool = poolFromEnvironment(
                environment,
                "REPORTING_CLICKHOUSE_READ_",
                "clickhouse-read",
                null
        );
        return new ReportingRuntimeConfiguration(
                readPool,
                poolFromEnvironment(
                        environment,
                        "REPORTING_CLICKHOUSE_WRITE_",
                        "clickhouse-write",
                        readPool
                )
        );
    }

    private static ClickHousePoolConfiguration poolFromEnvironment(
            Map<String, String> environment,
            String prefix,
            String defaultPoolName,
            ClickHousePoolConfiguration fallback
    ) {
        return new ClickHousePoolConfiguration(
                value(environment, prefix + "JDBC_URL", fallback == null ? null : fallback.jdbcUrl()),
                value(environment, prefix + "USERNAME", fallback == null ? null : fallback.username()),
                value(environment, prefix + "PASSWORD", fallback == null ? null : fallback.password()),
                value(environment, prefix + "POOL_NAME", defaultPoolName),
                integer(environment, prefix + "MAXIMUM_POOL_SIZE", 10),
                integer(environment, prefix + "MINIMUM_IDLE", 0),
                milliseconds(environment, prefix + "CONNECTION_TIMEOUT_MS", 30_000),
                milliseconds(environment, prefix + "VALIDATION_TIMEOUT_MS", 5_000),
                milliseconds(environment, prefix + "IDLE_TIMEOUT_MS", 600_000),
                milliseconds(environment, prefix + "MAXIMUM_LIFETIME_MS", 1_800_000),
                environment.get(prefix + "CONNECTION_TEST_QUERY")
        );
    }

    private static String value(Map<String, String> environment, String key, String fallback) {
        String value = environment.get(key);
        if (value == null || value.isBlank()) {
            if (fallback == null) {
                throw new IllegalArgumentException(key + " is required");
            }
            return fallback;
        }
        return value;
    }

    private static int integer(Map<String, String> environment, String key, int defaultValue) {
        String value = environment.get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(key + " must be an integer", exception);
        }
    }

    private static Duration milliseconds(Map<String, String> environment, String key, long defaultValue) {
        String value = environment.get(key);
        if (value == null || value.isBlank()) {
            return Duration.ofMillis(defaultValue);
        }
        try {
            return Duration.ofMillis(Long.parseLong(value));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(key + " must be milliseconds", exception);
        }
    }
}
