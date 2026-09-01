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

15-minute and rollup quality percentages use `Decimal(13, 10)`. This retains the calculation
core's scale-10 `RoundingMode.HALF_UP` results, including the full
`100.0000000000` value. The four detailed percentages remain authoritative;
the generic percentage is convenience-only.

Rollup quality sums use `Decimal(18, 10)`, retaining exact scale-10 source sums
for the supported hourly/day/month/year horizons.

All Measurement rollup tables store both ends of the bucket in UTC and local
form: `bucket_start_utc`, `bucket_end_utc`, `bucket_start_local`, and
`bucket_end_local`, together with `time_zone`. The UTC boundaries provide
unambiguous identity and duration; the local boundaries provide the reporting
contract across timezone and DST changes.

Metering values use `Decimal(76, 20)`. This contains the observed legacy export
(maximum scale 10) and the current scale-20 dependency-factor compatibility
case without binary conversion. Reporting protobufs carry these values as
plain decimal strings. A future adapter must validate precision and scale and
reject an out-of-contract value; it must not silently round to fit ClickHouse.

## Executable schema contract

All six DDL files are executed by `tests:storage-contract` against pinned
ClickHouse `26.4.4.38`. The executable checks cover the physical
`Decimal(76, 20)` type, scale-10 quality round trips, nullable consumption and
rollup statistics, exact UTC instants, local wall-clock fields, `ZoneId` text,
and the two distinct UTC identities of the repeated Europe/Warsaw autumn hour.

These tests validate the schema boundary only. They do not provide a
production ClickHouse client, migration runner, or reporting query adapter.

## Stateless adapter

`adapters:clickhouse-reporting` now provides the first production storage
boundary:

- strict mappings for Input/Measurement 15-minute rows and all four rollup
  tables;
- rejection of out-of-contract decimals and sub-millisecond timestamps before
  SQL execution;
- correction writes through increasing `calculation_version`;
- mandatory calculation run/version provenance with nullable originating
  command provenance for live quarter writes;
- prevalidated Input, Measurement, and rollup batch writes using one connection
  per operation and one prepared statement per populated target table;
- current-row reads using version/update ordering and `LIMIT 1 BY`, avoiding
  unconditional `FINAL` queries;
- mandatory client/identifier scoping and inclusive range predicates; and
- exact nullable decimal and UTC/local/timezone mapping to reporting protobufs.

Connection pooling remains outside this library boundary but is required in the
later reporting/runtime milestone. That runtime will inject pooled JDBC
connections through `SqlConnectionProvider`, own pool lifecycle/configuration,
and evaluate isolated read/write capacity. The adapter now provides a JDK-only
`DataSourceConnectionProvider` convenience bridge without selecting or owning
a pool implementation. Closing an adapter-borrowed connection remains the
return-to-pool boundary.

Schema migration orchestration, deletion markers, retention operations, and
throughput/load benchmarking remain outside this boundary.
The current DDL has no tombstone marker, so deletion semantics must be designed
explicitly rather than represented as a zero/null replacement row. A mixed
rollup batch is not transactionally atomic across its separate target tables;
versioned writes provide retry safety.
