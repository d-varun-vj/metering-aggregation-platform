package com.metering.platform.reporting.runtime;

import java.util.Optional;

public record ClickHousePoolHealth(
        ClickHousePoolMetrics metrics,
        Optional<String> failureMessage
) {

    public ClickHousePoolHealth {
        failureMessage = failureMessage == null ? Optional.empty() : failureMessage;
    }

    public boolean healthy() {
        return failureMessage.isEmpty();
    }
}
