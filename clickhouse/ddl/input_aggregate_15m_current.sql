CREATE TABLE IF NOT EXISTS input_aggregate_15m_current
(
    client_id UInt64,

    physical_location_id Nullable(UInt64),
    physical_group_id Nullable(UInt64),

    device_id Nullable(UInt64),
    subdevice_id Nullable(UInt64),
    input_id UInt64,

    read_time_utc DateTime64(3, 'UTC'),

    -- Optional validation fields during migration; can be removed later if not needed.
    base_value_without_initial Nullable(Decimal(76, 20)),
    initial_value Nullable(Decimal(76, 20)),

    -- Business value. Target behaviour: include initial_value if possible.
    value Nullable(Decimal(76, 20)),

    interpolated UInt8,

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
    input_id,
    read_time_utc
);
