CREATE TABLE IF NOT EXISTS measurement_aggregate_monthly_current
(
    client_id UInt64,

    location_id UInt64,
    group_id UInt64,
    measurement_id UInt64,

    bucket_start_utc DateTime64(3, 'UTC'),
    bucket_end_utc DateTime64(3, 'UTC'),
    bucket_start_local DateTime64(3),
    bucket_end_local DateTime64(3),
    time_zone LowCardinality(String),

    value Nullable(Decimal(76, 20)),
    consumption Nullable(Decimal(76, 20)),

    min_consumption_by_read_time Nullable(Decimal(76, 20)),
    min_consumption Nullable(Decimal(76, 20)),
    max_consumption Nullable(Decimal(76, 20)),
    avg_consumption Nullable(Decimal(76, 20)),

    values_count UInt32,
    expected_15m_points UInt32,

    value_incomplete_quality_sum Decimal(18, 10),
    value_interpolated_quality_sum Decimal(18, 10),
    consumption_incomplete_quality_sum Decimal(18, 10),
    consumption_interpolated_quality_sum Decimal(18, 10),

    value_incomplete_quality_percent Decimal(13, 10),
    value_interpolated_quality_percent Decimal(13, 10),
    consumption_incomplete_quality_percent Decimal(13, 10),
    consumption_interpolated_quality_percent Decimal(13, 10),
    quality_percent Decimal(13, 10),

    calculation_run_id String,
    calculation_version UInt64,

    created_at DateTime64(3, 'UTC'),
    updated_at DateTime64(3, 'UTC')
)
ENGINE = ReplacingMergeTree(calculation_version)
PARTITION BY toYYYYMM(bucket_start_utc)
ORDER BY
(
    client_id,
    location_id,
    group_id,
    measurement_id,
    bucket_start_utc
);
