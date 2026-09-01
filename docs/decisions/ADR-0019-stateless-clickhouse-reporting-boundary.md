# ADR-0019: Use a Stateless JDBC ClickHouse Reporting Boundary

## Status

Accepted

## Context

The aggregate schemas and Java reporting protobuf are executable contracts.
The next boundary must store calculated domain rows and serve the existing
business endpoint distinctions without coupling the verified calculation core
to an application framework.

ClickHouse `ReplacingMergeTree` replacement is asynchronous. A reporting read
that simply scans the table can temporarily observe more than one calculation
version for a logical aggregate key. Using `FINAL` for every report is not a
safe high-volume default.

Legacy quarter endpoints also apply different completeness predicates:

- `MeasurementValueQuarterRepository.findNonIncompleteReadingsForRange` uses
  value incomplete quality;
- `findNonIncompleteConsumptionsForRange` uses consumption incomplete quality;
- `findMeasurementReadingsAndConsumptions` requires a complete value and maps
  consumption to null when consumption incomplete quality is zero.

Legacy ratios `1` and `0` correspond to target percentages `100` and `0`.

## Decision

- Add `adapters:clickhouse-reporting` as a Java 17 module outside the pure
  calculation libraries.
- Use standard JDBC with an injected `SqlConnectionProvider`; do not introduce
  Spring, JPA, Hibernate, or a service runtime in this milestone.
- Keep the ClickHouse JDBC driver scoped to this adapter's runtime.
- Validate every decimal before a write. Reject excess scale or precision;
  never round to fit `Decimal(76, 20)`, `Decimal(13, 10)`, or
  `Decimal(18, 10)`.
- Reject timestamps with precision beyond `DateTime64(3)` and validate local
  timestamps against the UTC instant plus IANA `ZoneId`.
- Write Input and Measurement 15-minute rows and all four Measurement rollup
  granularities using the checked-in six-table schema.
- Expose immutable Input, Measurement, and rollup write envelopes. Validate a
  complete batch before opening a connection; an empty batch is a no-op.
- Execute each non-empty write operation on one connection with one JDBC batch
  per populated target table. Group mixed rollups by granularity/table. Keep
  single-row methods as compatibility delegates to singleton batches.
- Resolve current rows by ordering calculation version and update time, then
  selecting one row per logical key with ClickHouse `LIMIT 1 BY`. Apply
  completeness filtering only after that current row is selected.
- Preserve inclusive `from` and `to` predicates and deterministic series/time
  ordering.
- Normalize the legacy endpoint predicates to percentage storage:
  - reading completeness is `value_incomplete_quality_percent >= 100`;
  - consumption completeness is
    `consumption_incomplete_quality_percent >= 100`;
  - combined data filters by complete value and suppresses consumption when
    consumption incomplete quality equals zero.
- Treat aggregate reads as consumption-oriented for `allow_incomplete`.
- Reconstruct Measurement response timestamps from UTC and stored `ZoneId`,
  and fail if the stored local wall time disagrees.
- Present Input timestamps in UTC because the current Input table and request
  contract have no Input-timezone metadata. This does not change the
  Measurement-timezone requirement.
- Leave the two aggregate-series summary quality strings unset. The four
  point-level quality fields are authoritative, while the legacy denominator
  for partial ranges and wholly absent buckets remains an explicitly recorded
  compatibility evidence gap.

## Consequences

- The future service transport can delegate to stateless Java methods that
  already return generated protobuf messages.
- ReplacingMergeTree merge timing cannot expose an older row after a newer
  version has been written.
- Database clients receive exact fixed-scale decimal strings and protobuf
  presence for nullable values and statistics.
- Input and Measurement batches use one prepared statement each. A mixed
  rollup batch uses one connection and one prepared statement for each
  populated granularity table.
- Complete in-memory validation prevents validation errors from creating
  partial database writes. ClickHouse does not provide cross-table transaction
  atomicity for mixed rollups; callers retry using the same logical keys and
  calculation versions after uncertain database/network failures.
- Correction writes are supported through higher calculation versions.
  Deletion/tombstone behavior is not invented because the validated schema has
  no deletion marker; it remains a later bounded storage decision.
- gRPC server stubs, export jobs, reprocessing status, Kafka, and Flink remain
  outside this milestone.
