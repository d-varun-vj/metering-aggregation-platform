# Current Milestone

## Status

Legacy calculation discrepancy resolution is complete for the currently
identified source-proven cases. The pure-Java core, 13 golden scenarios,
generated Java 17 reporting contract, and executable ClickHouse schema
contracts pass a clean Java 17 build. The stateless ClickHouse storage/reporting
boundary now writes all six aggregate tables and implements six generated read
request types, including source-verified Measurement quarter edges. A Java 17
reporting runtime owns separately configurable
read/write HikariCP pools and injects them through the stateless boundary.
This is selected-fixture compatibility, not universal endpoint equivalence. No
runtime Kafka, Flink, gRPC server, or application framework was introduced.

## Compatibility changes completed

- `QuarterTimeBuckets` now uses the legacy minute-only end rounding, so an end
  such as `00:15:30` resolves to `00:15`.
- `InputAggregator` preserves the shared legacy single-reading exception.
- Incremental Input gap classification excludes quarters that equal a real
  boundary reading and uses the strict legacy threshold without floating point.
- Exact non-first incremental Input readings preserve the legacy
  previous-to-current two-step scale-10 `HALF_UP` calculation while retaining
  `interpolated=false`.
- Equal canonical duplicate values collapse; conflicting duplicate values are
  rejected because legacy source defines no deterministic winner.
- `MeasurementAggregator` retains quarters whose active Input contributions
  are all missing, with nullable value/consumption and populated quality.
- Incremental consumption continues to sum complete signed/factored per-Input
  deltas only.
- `QualityCalculator` normalizes the legacy scale-10 ratio result to a
  scale-10 percentage.
- `MeasurementRollupAggregator` uses elapsed timezone-aware quarter points for
  both behaviours: normal/spring/autumn Warsaw days use 96/92/100.
- Day/month/year client-visible quality percentages preserve the legacy
  integral materialized-view quality-sum mapping; exact sums remain retained.
- Consumption rollup statistics use legacy scale 10 `HALF_UP`, including null
  consumption behavior.

ADR-0016 records the rollup compatibility decision. ADR-0017 records the
lossless decimal storage/wire decision. ADR-0018 records the executable
contract gate before production adapters. ADR-0019 records the stateless JDBC
boundary, current-version selection, and endpoint-specific filtering.
ADR-0020 records that command/request provenance is optional for live quarter
writes while calculation run/version provenance remains mandatory. ADR-0021
records the reporting runtime's HikariCP read/write pool decision.

## Golden fixture inventory

| Provenance | Count |
|---|---:|
| `LEGACY_EXECUTION_EXPORT` | 0 |
| `LEGACY_DATABASE_EXPORT` | 2 |
| `LEGACY_CODE_VERIFIED` | 11 |
| `SPECIFICATION_ONLY` | 0 |
| **Total** | **13** |

The database fixtures prove 1,484 Input rows for Input `21202505169` and 1,482
automatic incremental Measurement rows for Measurement `21202505171`. The
source-verified fixtures cover Input boundaries/interpolation/strict next,
single-reading and range-rounding cases, automatic/virtual/incremental
Measurements, incomplete endpoint pairs, sign/factor, four quality fields,
normal rollups, and Warsaw spring/autumn DST rollups.

The deleted `KnownLegacyInputMismatchTest` is no longer needed: its two cases
now pass the ordinary exact golden comparator.

## Storage and reporting contract

- All aggregate metering fields use ClickHouse `Decimal(76, 20)`.
- All 15-minute and rollup quality percentages use `Decimal(13, 10)`.
- Rollup quality sums use `Decimal(18, 10)`.
- All rollup DDLs carry both UTC/local bucket boundaries and `time_zone`.
- Protobuf metering and quality values are plain decimal strings, with
  presence for nullable values/statistics; no `double` or `float` remains.
- `contracts:reporting-proto` generates Java 17 messages and descriptors using
  pinned protobuf/protoc `4.35.0`.
- Contract tests prove exact protobuf decimal/presence round trips.
- All six DDLs execute against pinned ClickHouse `26.4.4.38`; insert/read tests
  prove wide-decimal scale, scale-10 quality, null consumption/statistics,
  UTC/local boundaries, and distinct repeated Warsaw-hour identities.
- `adapters:clickhouse-reporting` validates decimals/timestamps before writes,
  fully validates batches before opening a connection, writes Input/Measurement
  quarter rows and four rollup granularities, resolves current calculation
  versions, and maps six read operations to protobuf.
- Input and Measurement quarter rows accept nullable `command_id` provenance;
  live calculations do not fabricate commands, while supplied historical
  command identifiers remain stored.
- Empty batches are no-ops. Each non-empty operation uses one connection;
  mixed rollups use one prepared statement per populated granularity table.
  Single-row APIs delegate to the same batch path.
- `DataSourceConnectionProvider` now adapts any runtime-owned JDK `DataSource`
  to `SqlConnectionProvider`; the adapter still owns no concrete pool,
  configuration, metrics, or lifecycle.
- Reading, consumption, and combined completeness predicates match the
  normalized legacy repository conditions. Aggregate filtering follows the
  documented consumption-oriented target contract.

## Verification

```text
:libs:time-bucket-core:test       BUILD SUCCESSFUL
:libs:quality-core:test           BUILD SUCCESSFUL
:libs:aggregation-core:test       BUILD SUCCESSFUL
:tests:legacy-compatibility:test  BUILD SUCCESSFUL
:contracts:reporting-proto:test   BUILD SUCCESSFUL
:adapters:clickhouse-reporting:test BUILD SUCCESSFUL
:services:reporting-runtime:test   BUILD SUCCESSFUL
:tests:storage-contract:test      BUILD SUCCESSFUL
./gradlew clean test              BUILD SUCCESSFUL
```

The clean build executed 123 tests: 123 passed, 0 failed, 0 errored, and 0 were
skipped. This includes eight reporting-runtime tests and three quarter-edge
contract/boundary tests. Dependency reports keep the calculation modules free
of application frameworks.
The generated contract depends only on protobuf Java at runtime. The new adapter
depends on the domain/contract modules plus the ClickHouse JDBC driver;
Testcontainers remains test-only.

## Remaining evidence limits

- There is no checked-in legacy rollup database/API export; rollup fixtures are
  independently derived from production SQL and response classes.
- Partial range edge plans that mix quarter and continuous-aggregate rows need
  API-export fixtures before claiming complete response equivalence.
- The supplied Measurement export covers `PLUS × 1`; other sign/factor and
  incomplete cases are source-verified rather than RDS-export verified.
- All-null legacy rollup consumption may hit null-sensitive old min/max code;
  the new core returns nullable statistics instead of reproducing an exception.
- Aggregate-series summary quality remains unset because partial-range and
  wholly absent-bucket legacy denominators lack export-backed evidence.
- The validated schema has no tombstone marker, so deletion/orphan removal is
  not part of the current writer.

See `docs/compatibility/OPEN-DISCREPANCIES.md` for the resolution sources and
these remaining evidence limits.

## Recommended next bounded milestone

Expand response compatibility evidence before adding network transport:

1. obtain legacy partial-range and wholly absent-bucket aggregate exports;
2. resolve the aggregate-series summary quality denominator and add fixtures;
3. add ClickHouse-backed recovery, exhaustion, and load tests before setting
   production pool and batch defaults;
4. then add a thin gRPC transport around the stateless boundary;
5. do not change the verified aggregation calculators.

The runtime owns HikariCP `7.1.0`, pool lifecycle, environment configuration,
read/write separation, basic health, and pool utilization snapshots. Production
sizing remains deferred until ClickHouse-backed load evidence exists. The
existing `SqlConnectionProvider` injection point keeps the adapter independent
of the pool lifecycle.

Keep Kafka/Flink aggregation jobs outside that milestone.

## Commands

```bash
./gradlew :libs:time-bucket-core:test
./gradlew :libs:quality-core:test
./gradlew :libs:aggregation-core:test
./gradlew :tests:legacy-compatibility:test
./gradlew :contracts:reporting-proto:test
./gradlew :adapters:clickhouse-reporting:test
./gradlew :tests:storage-contract:test
./gradlew clean test
./gradlew :libs:aggregation-core:dependencies --configuration runtimeClasspath
./gradlew :contracts:reporting-proto:dependencies --configuration runtimeClasspath
./gradlew :adapters:clickhouse-reporting:dependencies --configuration runtimeClasspath
./gradlew :tests:legacy-compatibility:dependencies --configuration testRuntimeClasspath
./gradlew :tests:storage-contract:dependencies --configuration testRuntimeClasspath
```
