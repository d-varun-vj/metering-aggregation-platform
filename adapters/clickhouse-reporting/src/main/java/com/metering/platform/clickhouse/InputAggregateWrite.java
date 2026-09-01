package com.metering.platform.clickhouse;

import com.metering.platform.domain.InputAggregate15m;
import java.util.Objects;

public record InputAggregateWrite(
        InputAggregate15m aggregate,
        InputStorageDimensions dimensions,
        AggregateWriteMetadata metadata
) {
    public InputAggregateWrite {
        Objects.requireNonNull(aggregate, "aggregate is required");
        Objects.requireNonNull(dimensions, "dimensions are required");
        Objects.requireNonNull(metadata, "metadata is required");
    }
}
