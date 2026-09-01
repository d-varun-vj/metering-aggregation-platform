package com.metering.platform.reporting.runtime;

public record ClickHousePoolMetrics(
        String poolName,
        int activeConnections,
        int idleConnections,
        int totalConnections,
        int awaitingThreads
) {
}
