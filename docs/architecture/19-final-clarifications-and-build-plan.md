# Final Clarifications and Build Plan

This document records the latest confirmed clarifications before starting implementation.

## Time handling

Input and Measurement processing may store UTC timestamps internally, but data returned by the Aggregator Reporting Service must be presented in the Measurement timezone.

For Measurement aggregate tables, store both:

- `read_time_utc`
- `read_time_local`
- `time_zone`

The primary timestamp returned to the application for Measurement reporting should be the Measurement-local timestamp. UTC may be exposed as an optional diagnostic field.

## Grace period

The initial live aggregation grace period is `0`.

For a bucket `10:00–10:15`, aggregation should run immediately at `10:15`. If a value arrives after that, it is treated as a late update and must update:

1. Input 15-minute aggregate.
2. Dependent Measurement 15-minute aggregate.
3. Hourly, daily, monthly, and yearly rollups.

The system must keep grace period configurable for the future.

## Quality percent

The four detailed Measurement quality fields are authoritative:

- `value_interpolated_quality_percent`
- `value_incomplete_quality_percent`
- `consumption_interpolated_quality_percent`
- `consumption_incomplete_quality_percent`

The generic `quality_percent` field is only a convenience field. It should be calculated conservatively as:

```text
quality_percent = min(
  value_interpolated_quality_percent,
  value_incomplete_quality_percent,
  consumption_interpolated_quality_percent,
  consumption_incomplete_quality_percent
)
```

Specific report APIs must continue to use the relevant detailed quality field.

## Higher-granularity quality denominator

Legacy source verification supersedes the former behaviour-specific split.
For every Measurement behaviour:

```text
denominator = elapsed timezone-aware minutes in the bucket / 15
```

A normal daily bucket has 96 points. Europe/Warsaw spring and autumn
transition days have 92 and 100 respectively. Day/month/year percentages also
preserve the legacy materialized-view integral quality-sum conversion.

## Hourly granularity

Hourly aggregates should be physically precomputed. A one-year hourly report can be large, and reading hourly data directly from an hourly table is more predictable than scanning 15-minute aggregates at request time.

## Historical reprocessing concurrency

Use separate concurrency controls:

```text
historical.input.max-concurrency = 10
historical.measurement.max-concurrency = 10
```

The limit applies to active historical partitions/jobs, not necessarily top-level user requests.

If an Input historical job is running, an overlapping dependent Measurement historical job must wait behind it. Live Input aggregation must not block Measurement historical reprocessing.

## Reporting API style

The browser-facing application may expose REST. The internal call from that application to the Aggregator Reporting Service can use gRPC.

Expose both:

- unary RPCs for normal dashboard/report queries
- server-streaming RPCs for large time-series responses
- async export job APIs for downloadable report files

Flink jobs must not expose reporting APIs. Reporting services should be stateless readers over ClickHouse.

## Language and framework

- Flink jobs: Java 17.
- Shared aggregation libraries: Java 17 compatible.
- Non-Flink services: latest stable Java/Spring stack that is compatible with their dependencies.

## Implementation start

Start with pure Java libraries and tests before building Kafka/Flink/ClickHouse integration:

1. `domain-model`
2. `time-bucket-core`
3. `quality-core`
4. `aggregation-core`

The first goal is to reproduce existing aggregation semantics with deterministic unit tests.
