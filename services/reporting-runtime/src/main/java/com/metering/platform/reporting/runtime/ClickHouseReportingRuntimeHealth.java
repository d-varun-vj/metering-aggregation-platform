package com.metering.platform.reporting.runtime;

import java.util.Objects;

public record ClickHouseReportingRuntimeHealth(
        ClickHousePoolHealth readPool,
        ClickHousePoolHealth writePool
) {

    public ClickHouseReportingRuntimeHealth {
        Objects.requireNonNull(readPool, "readPool is required");
        Objects.requireNonNull(writePool, "writePool is required");
    }

    public boolean healthy() {
        return readPool.healthy() && writePool.healthy();
    }
}
