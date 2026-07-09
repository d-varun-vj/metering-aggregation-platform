# ClickHouse Storage Design

## Purpose

ClickHouse is the aggregate/reporting store.

Reports must read only precomputed aggregates.

## Retention

All granularities retained for 3 years initially.

Older years may use stronger compression or colder storage but must remain queryable.

## Compression/tiering

Recommended:

```text
0–12 months: hot storage
12–36 months: compressed/warm/cold storage
```

Do not delete aggregate data within the 3-year retention window.

Historical reaggregation must still work if year 2 and 3 data is compressed.

## Current vs versioned tables

Use current aggregate tables for serving.

Optionally maintain versioned tables for operational/debug history.

`ReplacingMergeTree(calculation_version)` is acceptable for current tables, but reporting queries should avoid relying on expensive `FINAL` at high volume. Consider materialized current tables or controlled replacements once write patterns are finalized.

## Core tables

- input_aggregate_15m_current
- measurement_aggregate_15m_current
- measurement_aggregate_hourly_current
- measurement_aggregate_daily_current
- measurement_aggregate_monthly_current
- measurement_aggregate_yearly_current

Input rollup tables may also exist if Input-level rollups are required for internal reprocessing or debugging.

## Key ordering

Input:

```text
client_id, input_id, read_time_utc
```

Measurement:

```text
client_id, location_id, group_id, measurement_id, read_time_utc
```

## DDL drafts

See `clickhouse/ddl`.
