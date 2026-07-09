# Rollups and Granularity

## Required granularities

- 15 minutes
- hourly
- daily
- monthly
- yearly

## Automatic refresh rule

Whenever a 15-minute aggregate changes, all affected higher granularities must be refreshed automatically.

No extra request is required.

This applies to:

- live data
- late data
- corrections
- manual reprocessing
- metadata-triggered reprocessing
- backfill

## Hourly decision

Hourly should be physically precomputed in ClickHouse.

Reason: one-year hourly reports can be requested. Precomputed hourly rows reduce scans and keep reporting predictable.

## Rollup source

Compatibility-first approach:

```text
hourly/daily/monthly/yearly are generated from 15-minute Measurement aggregates
```

This matches current behaviour where daily/monthly/yearly materialized views are generated directly from 15-minute Measurement data.

Later optimization can benchmark hierarchical rollups:

```text
monthly from daily
yearly from monthly
```

but only if exact semantics remain preserved.

## Rollup value semantics

For higher granularity Measurement aggregates:

```text
value = first 15-minute value by read_time
consumption = sum 15-minute consumption
min_consumption_by_read_time = first consumption by read_time
min_consumption = min 15-minute consumption
max_consumption = max 15-minute consumption
avg_consumption = total consumption / values_count
values_count = number of actual 15-minute rows
```

## Quality sums and percentages

Store sums:

```text
value_incomplete_quality_sum
value_interpolated_quality_sum
consumption_incomplete_quality_sum
consumption_interpolated_quality_sum
```

Then calculate percentages according to Measurement type:

Incremental:

```text
quality_percent = quality_sum / expected_15m_points
```

Non-incremental:

```text
quality_percent = quality_sum / values_count
```

## Time zones

Daily/monthly/yearly rollups use latest Measurement timezone.

Reports present Measurement timestamps in Measurement timezone.

## Coalescing

Do not refresh the same rollup repeatedly for many 15-minute updates.

Use dirty keys:

```text
client_id + entity_type + entity_id + granularity + bucket_start
```

Example: reprocessing one Input for 61 days may produce 5,857 quarter updates but only about 62 daily buckets and 1 yearly bucket.
