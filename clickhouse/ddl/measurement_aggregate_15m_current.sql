CREATE TABLE IF NOT EXISTS measurement_aggregate_15m_current
(
    client_id UInt64,

    location_id UInt64,
    group_id UInt64,
    measurement_id UInt64,

    read_time_utc DateTime64(3, 'UTC'),
    read_time_local DateTime64(3),
    time_zone LowCardinality(String),

    value Nullable(Decimal(76, 20)),
    consumption Nullable(Decimal(76, 20)),

    value_interpolated_quality_percent Decimal(13, 10),
    value_incomplete_quality_percent Decimal(13, 10),
    consumption_interpolated_quality_percent Decimal(13, 10),
    consumption_incomplete_quality_percent Decimal(13, 10),

    -- Convenience only. Detailed fields above are authoritative.
    quality_percent Decimal(13, 10),

    -- Optional originating command/request. Live aggregation has no command.
    command_id Nullable(String),
    calculation_run_id String,
    calculation_version UInt64,

    created_at DateTime64(3, 'UTC'),
    updated_at DateTime64(3, 'UTC')
)
ENGINE = ReplacingMergeTree(calculation_version)
PARTITION BY toYYYYMM(read_time_utc)
ORDER BY
(
    client_id,
    location_id,
    group_id,
    measurement_id,
    read_time_utc
);
