package com.metering.platform.clickhouse;

import java.time.Instant;
import java.util.Objects;

public record AggregateWriteMetadata(
        String commandId,
        String calculationRunId,
        long calculationVersion,
        Instant createdAt,
    Instant updatedAt
) {
    public AggregateWriteMetadata {
        if (commandId != null && commandId.isBlank()) {
            throw new IllegalArgumentException("commandId must not be blank when present");
        }
        requireText(calculationRunId, "calculationRunId");
        if (calculationVersion < 0) {
            throw new IllegalArgumentException("calculationVersion must not be negative");
        }
        Objects.requireNonNull(createdAt, "createdAt is required");
        Objects.requireNonNull(updatedAt, "updatedAt is required");
        ClickHouseTimeContract.requireMillisecondPrecision(createdAt, "createdAt");
        ClickHouseTimeContract.requireMillisecondPrecision(updatedAt, "updatedAt");
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt must not be before createdAt");
        }
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
    }
}
