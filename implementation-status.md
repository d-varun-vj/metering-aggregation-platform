# Metering Aggregation Platform — Implementation Status

> Verified 2026-08-07 against branch `main`, HEAD `4248300`, the current
> working tree, all eight repository commits, the supplied CSV exports, and
> read-only legacy source at `../rhino-energy/aggregator`. No commit or push was
> performed.

## Executive status

The repository implements a framework-independent Java 17 calculation core
for Input and Measurement 15-minute aggregates and Measurement
hourly/daily/monthly/yearly rollups. Thirteen golden scenarios now match
independently derived legacy results. Generated Java 17 reporting messages and
all six ClickHouse DDLs are executable contracts. A stateless Java 17 JDBC
boundary now writes and reads those contracts, including source-verified
Measurement quarter edges. The clean build runs 122 passing tests.

The distributed platform is not implemented: there are no Kafka/Flink jobs,
metadata projector, object-storage adapter, networked reporting service, or
reprocessing orchestrator. `services:reporting-runtime` owns separately
configurable ClickHouse read/write pools, but transport and process hosting are
not implemented.

## Original architecture goal

Build a production-ready multi-client utility metering platform that first
preserves legacy business results, then replaces the legacy technology with:

```text
providers -> canonical readings -> Kafka + object storage
          -> Flink Input 15m -> ClickHouse
          -> Flink Measurement 15m -> ClickHouse
          -> automatic hour/day/month/year rollups
          -> stateless Reporting Service
```

Compatibility remains ahead of optimization or framework integration.

## Confirmed requirements and decisions

### Identity, time, and boundaries

- `client_id` is mandatory and globally unique; `tenant_id` is optional.
- Reporting and physical hierarchies remain distinct.
- Aggregation/storage keys use UTC; Measurement presentation uses the latest
  Measurement `ZoneId` with local timestamps retained.
- Requested `from` and `to` are inclusive.
- Legacy quarter command rounding ignores seconds/nanoseconds when deciding
  whether a minute is already quarter-aligned.
- Local hour/day/month/year boundaries use `java.time` zone rules, including
  repeated or skipped DST hours.
- Initial live grace remains zero and configurable.

### Input calculation

- Incremental Input uses previous/next boundary readings and scale-10
  `HALF_UP` linear interpolation.
- With exactly one raw reading, the shared legacy exception emits a quarter at
  or before it when the whole-second distance is below 900.
- An actual boundary reading is never marked interpolated. Other quarters are
  degraded only when the reading gap is strictly greater than
  `floor(expectedIntervalSeconds × 1.5)`.
- Non-incremental Input uses the first reading at/after the quarter only when
  it is strictly less than 15 minutes later.
- Missing Input quarters are absent rows.
- Business value includes `initialValue`; base/initial/final values remain
  separate for validation.
- Input multiplicand is not applied. Sign and factor belong to each
  Measurement dependency.
- Equivalent canonical duplicates collapse; conflicting current values at the
  same canonical key are rejected.

### Measurement calculation

- Measurement aggregation consumes `InputAggregate15m`, never raw readings.
- Formula is `SUM(input_value × dependency_factor × dependency_sign)`.
- Non-incremental consumption equals value.
- Incremental consumption sums signed/factored per-Input deltas only when that
  Input has both T and T+15m values and is active at both endpoints.
- The requested final incremental quarter needs the extra Input quarter.
- If dependencies are active but every current contribution is missing, the
  Measurement row is retained with nullable value/consumption and degraded
  quality. No row is emitted when no dependency is active.

### Quality and rollups

- Four scale-10 percentage fields are authoritative; generic quality is their
  minimum only.
- Fifteen-minute quality is normalized from the legacy scale-10 ratio, not
  recalculated at two decimal places.
- Rollup denominator for both behaviours is elapsed timezone-aware minutes /15.
  Europe/Warsaw daily counts are 96 normal, 92 spring, and 100 autumn.
- Day/month/year percentages preserve the legacy integral materialized-view
  quality-sum conversion; exact percentage sums remain separately retained.
- Rollup value is first by UTC time; consumption is a nullable sum; first,
  min, max, and average preserve legacy semantics and scale-10 arithmetic.
- Average divides by all actual rows (`valuesCount`), including rows with null
  consumption. All-null consumption produces null statistics.

### Decimal and framework boundaries

- Calculation uses `BigDecimal`; no production pure module uses `double` or
  `float`.
- Aggregate metering DDL uses `Decimal(76, 20)`; quality percentages use
  `Decimal(13, 10)` and rollup sums `Decimal(18, 10)`.
- Reporting protobuf decimals are plain strings and nullable decimal fields
  use presence.
- Generated Java reporting messages target Java 17 and preserve exact decimal
  text and nullable presence through binary protobuf round trips.
- All six DDLs execute on pinned ClickHouse `26.4.4.38`; repeated local Warsaw
  hours remain distinct through their UTC boundaries.
- All adapter writes reject decimal/time values that cannot be represented
  exactly by the checked-in DDL.
- Current reads choose the highest calculation version before applying
  endpoint-specific completeness predicates.
- Pure modules contain no Spring, Flink, Kafka, ClickHouse client, SQS, JPA,
  Hibernate, Jackson, or Lombok dependency.

ADR-0016 explains the legacy-visible rollup decision. ADR-0017 explains the
decimal storage/wire decision. ADR-0018 makes executable contract validation a
gate before production storage/reporting adapters. ADR-0019 records the
stateless JDBC boundary.

## Components implemented

| Component | Current capability |
|---|---|
| `libs:domain-model` | Immutable metadata, dependency, 15-minute aggregate, and rollup records |
| `libs:time-bucket-core` | Legacy-compatible inclusive quarter generation |
| `libs:quality-core` | Scale-10 quality percentage and rollup helpers |
| `libs:aggregation-core` | Input, Measurement, and rollup pure calculations |
| `contracts:reporting-proto` | Generated Java 17 protobuf messages and descriptors |
| `adapters:clickhouse-reporting` | Prevalidated batched six-table writes, six stateless protobuf read boundaries, and a JDK DataSource bridge |
| `services:reporting-runtime` | HikariCP read/write pools, environment configuration, lifecycle, health, and utilization snapshots |
| `tests:legacy-compatibility` | Properties/TSV/CSV loader and exact 13-scenario golden comparisons |
| `tests:storage-contract` | Static contracts plus executable pinned-ClickHouse DDL/decimal/null/time tests |
| `clickhouse/ddl` | Six executable aggregate schemas |
| `proto` | Framework-neutral reporting service source contract |

## Current milestone files added or changed

Production calculation:

- `libs/time-bucket-core/.../QuarterTimeBuckets.java`
- `libs/quality-core/.../QualityCalculator.java`
- `libs/aggregation-core/.../InputAggregator.java`
- `libs/aggregation-core/.../MeasurementAggregator.java`
- `libs/aggregation-core/.../MeasurementRollupAggregator.java`

Focused tests and fixtures:

- corresponding tests in `libs/time-bucket-core`, `libs/quality-core`, and
  `libs/aggregation-core`;
- compatibility loader inventory and golden runner;
- deleted `KnownLegacyInputMismatchTest.java`;
- added `golden/incremental-measurement-incomplete-pair/`;
- promoted/fixed the two former mismatch and three rollup/DST scenarios.

Storage/reporting contracts:

- all six files under `clickhouse/ddl`;
- `proto/reporting_service.proto`;
- `contracts/reporting-proto/build.gradle.kts` and protobuf round-trip tests;
- `tests/storage-contract/build.gradle.kts`;
- storage precision/domain/protobuf contract tests;
- executable ClickHouse contract test using the pinned server image.

Stateless storage/reporting boundary:

- `adapters/clickhouse-reporting/build.gradle.kts`;
- injected SQL connection provider and immutable write metadata/dimensions;
- JDK-only `DataSourceConnectionProvider` for runtime-owned connection pools;
- immutable Input, Measurement, and rollup batch write envelopes;
- strict metering/quality/time contracts;
- prevalidated six-table aggregate batch writer with singleton delegates;
- Input, Measurement reading, consumption, combined, 15-minute, and rollup
  protobuf query mappings;
- focused validation and pinned-ClickHouse integration tests.

Documentation:

- `README.md`, `docs/CONFIRMED_DECISIONS.md`, `docs/NEXT_STEPS.md`;
- relevant architecture documents 08, 09, 10, 11, 13, 14, 17, and 19;
- ADR-0016, ADR-0017, ADR-0018, and ADR-0019;
- compatibility README/resolutions, current milestone, Step 001, and this file.

`settings.gradle.kts` includes the contract and adapter modules. No calculation
production source or calculation module build file changed in this milestone.

## Legacy provenance used

Input calculations:

- `TimeRoundingUtility.roundDownToQuarter/roundUpToQuarter`
- `AbstractInputCalculationService.calculateQuarters/calculateForSingle/isWithinQuarter`
- `IncrementalInputCalculationServiceImpl.calculateForMultiple/isAGap`
- `NotIncrementalInputCalculationServiceImpl.calculateForMultiple/isAGap`
- `CalculationUtil.interpolate`
- `InputValueRepository.findInputValues`

Measurement calculations:

- `MeasurementQuarterCalculator.calculate/applySignAndFactor`
- `CalculationUtil.applySignAndFactor`
- `IncrementalMeasurementDataAggregator.calculateMeasurementQuarterData`
- `NonIncrementalMeasurementDataAggregator.calculateMeasurementQuarterData`
- `AbstractMeasurementDataAggregator.getQuality/isInvalidReading`

Rollup/response:

- `create_day_view.sql`, `create_month_view.sql`, `create_year_view.sql`
- `BaseContinuousAggregate`
- `ContinuousAggregateMapper`
- `AggregatedMeasurementValueAggregator.aggregate/dataPoints`
- `AggregatedMeasurementValueMapper.createAggregatedConsumption`
- `ContinuousAggregateApiFacadeImpl.getMeasurementContinuousAggregates`
- `GranulationRangeResolver` and its quarter/day/month/year implementations

Quarter endpoint filtering:

- `MeasurementValueQuarterRepository.findNonIncompleteReadingsForRange`
- `MeasurementValueQuarterRepository.findNonIncompleteConsumptionsForRange`
- `MeasurementValueQuarterRepository.findMeasurementReadingsAndConsumptions`
- `MeasurementValueQuarterApiServiceImpl.getMeasurementReadings`
- `MeasurementValueQuarterApiServiceImpl.getMeasurementConsumptions`
- `MeasurementValueQuarterApiServiceImpl.getMeasurementReadingsAndConsumptions`

## Golden evidence

| Provenance | Count |
|---|---:|
| `LEGACY_EXECUTION_EXPORT` | 0 |
| `LEGACY_DATABASE_EXPORT` | 2 |
| `LEGACY_CODE_VERIFIED` | 11 |
| `SPECIFICATION_ONLY` | 0 |
| **Total** | **13** |

The supplied exports prove all 1,484 Input quarters for Input `21202505169`
and 1,482 Measurement quarters for Measurement `21202505171`. The remaining
11 fixtures are derived from exact legacy production methods and SQL, never
from the new calculator.

## Tests currently passing

| Test class | Tests |
|---|---:|
| `QuarterTimeBucketsTest` | 5 |
| `QualityCalculatorTest` | 5 |
| `InputAggregatorTest` | 14 |
| `MeasurementAggregatorTest` | 16 |
| `MeasurementRollupAggregatorTest` | 20 |
| `GoldenFixtureLoaderTest` | 2 |
| `LegacyGoldenCompatibilityTest` | 13 |
| `ClickHouseAggregateDomainContractTest` | 4 |
| `ClickHouseRollupQualityPrecisionTest` | 2 |
| `ReportingDecimalContractTest` | 1 |
| `ReportingProtoRoundTripTest` | 3 |
| `ClickHouseExecutableContractTest` | 4 |
| `ClickHouseDecimalContractTest` | 4 |
| `ClickHouseReportingBoundaryValidationTest` | 3 |
| `ClickHouseAggregateWriterValidationTest` | 5 |
| `DataSourceConnectionProviderTest` | 3 |
| `ClickHouseReportingBoundaryIntegrationTest` | 8 |
| `ReportingRuntimeConfigurationTest` | 3 |
| `ClickHouseReportingRuntimeTest` | 4 |
| `ClickHouseReportingRuntimeIntegrationTest` | 1 |
| **Total** | **122** |

Result: 122 passed, 0 failed, 0 errors, 0 skipped.

## Tests currently failing

None.

## Incomplete work

- No gRPC/HTTP reporting server, pagination, streaming transport, or export
  implementation.
- No gRPC/HTTP service host, schema migration runner, or ClickHouse-backed
  throughput/load evidence. Production pool sizing remains deferred until that
  evidence exists.
- No deletion/tombstone contract for correction-driven removal or orphan
  cleanup.
- No Kafka/Flink/object-storage/metadata/reprocessing implementation.
- No legacy API/database rollup export; rollup golden provenance is code/SQL.
- Partial-range aggregate response plans need more export-backed fixtures.
- Persistence update/delete/orphan behavior remains future adapter work and is
  deliberately outside calculation compatibility.

## Known technical risks

- Aggregate-series summary quality is intentionally unset until partial-range
  and wholly absent-bucket denominator behavior has legacy export evidence.
- Mixed rollup batches are not transactionally atomic across their four target
  tables; retry safety depends on stable logical keys and calculation versions.
- Batch sizes and sustained ClickHouse throughput have not yet been benchmarked,
  so runtime callers will still need bounded/configurable batch limits.
- The full build now requires access to a Docker daemon for pinned ClickHouse
  contract execution.
- Day/month/year legacy quality truncation is intentionally preserved but is a
  compatibility quirk that future product owners may later choose to retire.
- Legacy all-null rollup min/max code may throw; the new calculation returns
  null statistics because no client-visible numeric result exists.
- Partial aggregate requests can mix legacy quarter and materialized rows;
  source is traced, but API export evidence is incomplete.
- Duplicate conflict rejection requires ingestion to surface and quarantine
  invalid canonical state.
- Build execution depends on Gradle/Maven artifacts being cached or reachable.

## Important design decisions and reasons

| Decision | Reason |
|---|---|
| Per-dependency sign/factor and delta in Measurement aggregation | The same Input can participate differently in multiple Measurements; incomplete endpoint sets must not invent consumption |
| Retain null Measurement rows when active dependencies are missing | This is what legacy calculators persist and it carries authoritative quality evidence |
| Elapsed rollup denominator for both behaviours | Direct legacy response code has no behaviour branch and uses zoned elapsed minutes |
| Preserve materialized quality truncation but exact sums | Matches client-visible legacy output while retaining migration evidence |
| Reject conflicting canonical duplicates | Legacy has no deterministic tie-break; selecting a winner would invent behavior |
| Decimal strings plus wide ClickHouse Decimal | Prevent binary floating-point and scale loss |
| Generated contract plus pinned executable DDL gate | Proves wire presence and real database behavior before adapter code depends on either |
| Select current version before completeness filtering | Prevents asynchronous ClickHouse merges or older complete rows from changing the visible response |
| Optional originating command provenance | Live/event-triggered calculations do not have commands; calculation run/version remain the mandatory audit and replacement fields |
| Prevalidate then batch versioned writes | Validation failures cause no database writes; one connection per operation reduces overhead while stable versions make uncertain retries safe |
| Leave unverified aggregate summary quality unset | Avoids inventing partial-range/absent-bucket behavior while preserving four authoritative point qualities |
| Keep calculation modules framework-free Java 17 | Allows reuse by future Flink and bounded jobs without adapter coupling |

## Git history verified

| Commit | Contribution |
|---|---|
| `52f5c08` | Initial architecture, ADRs, proto and DDL drafts |
| `c4961f8` | Gradle and pure calculation skeleton |
| `84aa483` | Development guidance |
| `227e14d` | 15-minute compatibility expansion |
| `c203ac7` | Rollup calculation core |
| `02ab909` | Toolchain change later corrected in working implementation |
| `2d46b44` | ClickHouse DDL/storage contract milestone |

## Exact recommended next implementation steps

1. Add legacy exports/fixtures for partial aggregate ranges and wholly absent
   buckets.
2. Resolve and test aggregate-series summary quality fields.
3. Run ClickHouse-backed recovery and load tests before setting pool/batch
   production defaults, and export the runtime health/pool snapshots through
   application metrics.
4. Add a thin stateless gRPC service transport with limits and streaming around
   the pooled existing boundary.
6. Keep Kafka/Flink and changes to verified aggregation calculations outside
   that bounded milestone.

## Build and test commands

```bash
./gradlew projects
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
