package com.metering.platform.clickhouse;

import com.metering.platform.domain.MeasurementAggregate15m;
import java.util.Objects;

public record MeasurementAggregateWrite(
        MeasurementAggregate15m aggregate,
        AggregateWriteMetadata metadata
) {
    public MeasurementAggregateWrite {
        Objects.requireNonNull(aggregate, "aggregate is required");
        Objects.requireNonNull(metadata, "metadata is required");
    }
}
