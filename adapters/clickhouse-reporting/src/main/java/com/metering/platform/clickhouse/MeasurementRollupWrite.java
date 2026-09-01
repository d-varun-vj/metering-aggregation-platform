package com.metering.platform.clickhouse;

import com.metering.platform.domain.MeasurementRollupAggregate;
import java.util.Objects;

public record MeasurementRollupWrite(
        MeasurementRollupAggregate aggregate,
        AggregateWriteMetadata metadata
) {
    public MeasurementRollupWrite {
        Objects.requireNonNull(aggregate, "aggregate is required");
        Objects.requireNonNull(metadata, "metadata is required");
    }
}
