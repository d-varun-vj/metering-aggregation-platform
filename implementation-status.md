# Metering Aggregation Platform — Implementation Status

> Verified on 2026-07-24 against repository commit
> `02ab909` (`to jdk 21`), the current compatibility-harness working tree,
> Gradle configuration, test reports, architecture and decision documents,
> all six commits in repository history, and the read-only local legacy source
> at `../rhino-energy/aggregator`. No commit or push was performed.

## Executive status

The repository contains a working Java 17 pure-calculation foundation for
15-minute Input and Measurement aggregation plus hourly/daily/monthly/yearly
Measurement rollups. The four production-library modules and two test-only
contract/compatibility modules compile as Java 17, and the current 69 tests
pass. The repository does **not** yet contain the
runtime platform shown in the target architecture: there are no Kafka/Flink
jobs, metadata projector, object-storage writer, ClickHouse adapters, reporting
service, reprocessing orchestrator, or end-to-end tests.

Compatibility remains the first priority. The current code covers the main
15-minute rules, including legacy per-Input incremental consumption and
dependency-owned Measurement sign/factor. Five independently source-derived
fixtures, one supplied legacy Input database export, and one supplied legacy
Measurement database export now match the current core. Three rollup/DST
fixtures remain explicitly specification-only because their expectations were
not derived from a legacy execution or database export. Two further
source-derived fixtures intentionally preserve exact current-versus-legacy
Input mismatches. Complete equivalence has not been claimed.

## Original architecture goal

The original goal, recorded in `README.md` and
`docs/architecture/01-problem-context-and-goals.md`, is a production-ready,
multi-client utility-metering aggregation platform that:

1. preserves the legacy aggregator's business results before optimizing or
   changing technology;
2. receives device/provider readings and converts them to canonical Input
   readings;
3. retains current readings and limited correction history in object storage;
4. calculates Input 15-minute aggregates before calculating dependent
   Measurement 15-minute aggregates;
5. refreshes hourly, daily, monthly, and yearly Measurement rollups
   automatically;
6. serves reports from precomputed aggregates rather than recalculating in the
   reporting path;
7. supports live, late, corrected, backfilled, and metadata-triggered
   historical recalculation; and
8. scales from the current estate to millions of devices and Inputs without
   coupling business calculations to a particular framework.

The target flow remains:

```text
providers -> ingress -> canonical readings -> Kafka
          -> object-storage canonical history
          -> Flink Input aggregation -> ClickHouse Input 15m
          -> Flink Measurement aggregation -> ClickHouse Measurement 15m
          -> automatic rollups -> stateless Reporting Service
```

This is a target architecture, not the current executable repository state.

## Requirements and decisions confirmed so far

The following are confirmed by `docs/CONFIRMED_DECISIONS.md`, the accepted
ADRs, and the architecture documents.

### Identity and domain boundaries

- `client_id` is globally unique and mandatory; `tenant_id` is optional and is
  not an aggregation key.
- Reporting hierarchy and physical hierarchy are distinct. In particular,
  `location_id` and `physical_location_id` must not be unified.
- Automatic Measurements use the same dependency model as Virtual
  Measurements, with exactly one Input.
- Pure calculation modules must remain free of Spring, Flink, Kafka, SQS,
  ClickHouse, JPA/Hibernate, Jackson, and Lombok unless a later ADR changes the
  boundary.

### Time and execution semantics

- Canonical event/storage time is UTC.
- Measurement results presented to clients use the latest Measurement
  timezone; UTC and timezone data must remain available to disambiguate DST
  overlaps.
- Requested `from` and `to` ranges are inclusive, with the current calculation
  core rounding outward to quarter boundaries.
- Daily, monthly, and yearly buckets use the latest Measurement timezone.
- The initial live grace period is zero (`PT0M`) and must remain configurable.
- Flink jobs and all shared libraries used by Flink target Java 17.

### Input 15-minute behavior

- Incremental Inputs use the reading at or before a quarter and the reading at
  or after it, including boundary readings outside the requested range, then
  linearly interpolate.
- Interpolation uses legacy scale-10, `HALF_UP` decimal arithmetic.
- A gap is flagged when the bounding-reading separation is greater than 1.5
  times the Input reporting interval. The reporting interval is not a quality
  denominator.
- Non-incremental Inputs select the first reading at or after the quarter only
  when its distance is strictly less than 15 minutes. Exactly 15 minutes is
  rejected.
- A missing Input quarter produces no `InputAggregate15m` row.
- The business value includes `initial_value`; the domain record retains base,
  initial, and final values for legacy comparison.
- Input `multiplicand` is currently retained in metadata but is not applied by
  `InputAggregator`. Sign/factor multiplication belongs to each Measurement
  dependency because the same Input can be used differently by different
  Measurements.
- Current calculation code applies inclusive Input start/end activity bounds.

### Measurement 15-minute behavior

- Measurement aggregation consumes completed `InputAggregate15m` values, not
  raw readings.
- Value is `SUM(input_value * dependency_factor * dependency_sign)`.
- Non-incremental Measurement consumption equals its value.
- Incremental consumption is calculated per dependency as
  `SUM((input(T+15m) - input(T)) * factor * sign)`.
- An Input contributes to incremental consumption only when it is active and
  has values at both endpoints. This avoids subtracting partial totals with
  different Input sets.
- The requested final incremental Measurement quarter therefore requires Input
  data for the extra quarter at `to + 15m`.
- Missing all current Input values suppresses the Measurement row. If current
  values exist but no dependency has both current and next values, consumption
  is `null`.
- Measurement and Input activity bounds are applied inclusively.

### Quality behavior

- The four authoritative fields are value-interpolated,
  value-incomplete, consumption-interpolated, and consumption-incomplete
  quality.
- Values are exposed as percentages from `0.00` to `100.00`, normalizing the
  legacy ratio representation of `0..1`.
- For a non-incremental 15-minute Measurement, missing active Inputs degrade
  incomplete quality; missing or interpolated active Inputs degrade
  interpolated quality; consumption quality equals value quality.
- For an incremental 15-minute Measurement, value quality uses current points;
  consumption quality uses current and next points for each active dependency.
- The generic `quality_percent` is only a conservative convenience value equal
  to the minimum of the four fields; it must not replace endpoint-specific
  quality behavior.
- Repository decisions currently specify expected 15-minute points for
  incremental rollup quality (96 for a daily bucket even across DST) and actual
  `values_count` for non-incremental rollup quality. These rules are now
  implemented and tested in the pure rollup calculator using scale-10
  `HALF_UP` division.

### Platform and reprocessing decisions

- Kafka is the live/replayable backbone; object storage is canonical history;
  Flink performs live and bounded historical calculation; ClickHouse serves
  precomputed aggregates.
- The existing master-data database remains metadata source of truth. Jobs use
  projected latest metadata and do not query it per event.
- Historical processing uses metadata current when the job starts, not
  time-effective historical metadata.
- Input-affecting reprocessing reads current canonical readings from object
  storage; Measurement-only reprocessing reads Input 15-minute aggregates from
  ClickHouse.
- A 15-minute insert, correction, deletion, or replay must refresh every
  affected higher granularity. Input start/end changes must also remove or
  supersede out-of-range aggregates.
- Input and Measurement historical concurrency are separately limited to 10.
  Overlapping dependent historical Measurement work waits for relevant Input
  historical work, while live processing continues.
- Hourly aggregates are intentionally precomputed in the target even though
  the legacy implementation may construct hourly responses from quarter data.
- Stateless internal reporting uses unary/server-streaming gRPC; large exports
  are asynchronous files. Flink jobs do not expose reporting APIs.

## Git history and repository evolution

| Commit | Date | Verified contribution |
|---|---:|---|
| `52f5c08` | 2026-07-09 | Added the documentation-first architecture, ADR-0001 through ADR-0010, protobuf drafts, and ClickHouse DDL drafts. |
| `c4961f8` | 2026-07-19 | Added the Gradle wrapper/build, four pure-Java modules, initial domain/calculation code, unit tests, CI, ADR-0011 through ADR-0015, and implementation-step documents. |
| `84aa483` | 2026-07-19 | Added repository agent/development guidance and the current-milestone document. |
| `227e14d` | 2026-07-19 | Closed several 15-minute compatibility gaps and expanded Input, Measurement, quality, activity, timezone, DST-overlap, and quarter-boundary tests. |
| `c203ac7` | 2026-07-20 | Added the pure-Java Measurement rollup calculation core, domain records, quality precision helpers, tests, and documentation. |
| `02ab909` | 2026-07-24 | Changed the root shared-module Java toolchain and bytecode release from 17 to 21. The current milestone restores both to 17 in the working tree because shared libraries used by Flink and the compatibility module must remain Java 17 compatible. |

The rollup calculation core is committed in `c203ac7`; it is not an
uncommitted working-tree change.

## Current module dependency graph

```text
libs:domain-model       (no project dependencies)
libs:time-bucket-core   (no project dependencies)
libs:quality-core       (no project dependencies)

libs:aggregation-core
  api            -> libs:domain-model
  implementation -> libs:time-bucket-core
  implementation -> libs:quality-core

tests:legacy-compatibility (test source only; JAR disabled)
  testImplementation -> libs:domain-model
  testImplementation -> libs:time-bucket-core
  testImplementation -> libs:quality-core
  testImplementation -> libs:aggregation-core
```

All subprojects inherit Java 17 toolchains and Java 17 bytecode release from
the root build. Test dependencies are JUnit Jupiter 5.11.4, JUnit Platform
1.11.4, and AssertJ 3.27.3. The wrapper uses Gradle 9.6.1.

## Components already implemented

| Component | Current implementation | Status |
|---|---|---|
| Domain model | Immutable Java records/enums for canonical readings, Input metadata/15m aggregates, Measurement metadata/dependencies/15m aggregates, behavior, sign, source, and kind | Implemented for current calculation scope |
| Quarter bucketing | Outward quarter rounding and inclusive quarter generation | Implemented and unit-tested; nanosecond edge remains untested |
| Input 15m calculation | Incremental interpolation, gap classification, strict non-incremental next-value selection, initial value, identity/activity filtering, missing-row behavior | Implemented and unit-tested for listed cases |
| Measurement 15m calculation | Automatic/Virtual dependency model, per-dependency sign/factor, non-incremental consumption, incremental per-Input deltas, activity/client filtering, partial/missing behavior | Implemented and unit-tested for listed cases |
| 15m quality | Four detailed percentage fields plus conservative convenience minimum | Implemented and unit-tested through Measurement tests |
| Measurement timestamp representation | UTC instant, local timestamp, and `ZoneId`, including repeated local time at DST end | Implemented and unit-tested |
| Measurement rollup calculation | Hour/day/month/year local-calendar grouping, UTC/local boundaries, first/sum/min/max/average/count, four quality sums/percentages, nominal expected points, scale-10 arithmetic, and DST/leap-year handling | Implemented and unit-tested in the pure calculation layer |
| Legacy compatibility harness | Test-only Java 17 module, JDK TSV/properties/quoted-CSV loader, exact field-level comparisons, separate Input/Measurement ranges, provenance enforcement, five matching code-verified scenarios, two code-verified known mismatches, Input and Measurement database exports, and three specification-only rollup scenarios | Implemented for selected fixtures; not complete equivalence |
| Gradle/CI foundation | Four Java-library projects, two test-only projects, wrapper, JUnit/AssertJ configuration, GitHub Actions build | Implemented |
| ClickHouse schemas | SQL drafts for Input 15m and Measurement 15m/hour/day/month/year; rollup percentages preserve scale-10 values and have a resource-level contract test | Drafts only; no migration runner or ClickHouse integration tests |
| API/event contracts | Initial protobuf drafts | Drafts only; no protobuf generation or service implementation |

The production/runtime components from the target architecture are not present
in `settings.gradle.kts`; only the four `libs` modules and the test-only
`tests:legacy-compatibility` and `tests:storage-contract` modules are included.

## Files and modules added or changed

### Executable modules added by repository history

- `libs/domain-model`
  - `CanonicalInputReading.java`
  - `InputAggregate15m.java`
  - `InputMetadata.java`
  - `MeasurementAggregate15m.java`
  - `AggregationGranularity.java`
  - `MeasurementRollupAggregate.java`
  - `MeasurementInputDependency.java`
  - `MeasurementKind.java`
  - `MeasurementMetadata.java`
  - `MetricBehaviour.java`
  - `Sign.java`
  - `SourceType.java`
- `libs/time-bucket-core`
  - `QuarterTimeBuckets.java`
  - `QuarterTimeBucketsTest.java`
- `libs/quality-core`
  - `QualityCalculator.java`
  - `QualityCalculatorTest.java`
- `libs/aggregation-core`
  - `InputAggregator.java`
  - `MeasurementAggregator.java`
  - `MeasurementRollupAggregator.java`
  - `InputAggregatorTest.java`
  - `MeasurementAggregatorTest.java`
  - `MeasurementRollupAggregatorTest.java`

The root `settings.gradle.kts`, `build.gradle.kts`, checked-in Gradle wrapper,
and per-module build files were added with the module skeleton. No application,
adapter, Flink-job, or service module exists yet.

### Files changed by the committed 15-minute compatibility pass (`227e14d`)

- `AGENTS.md`
- `docs/CONFIRMED_DECISIONS.md`
- `docs/architecture/09-measurement-aggregation-semantics.md`
- `docs/architecture/10-quality-calculation.md`
- `docs/development/CURRENT_MILESTONE.md`
- `docs/implementation/STEP-001-aggregation-core.md`
- `libs/aggregation-core/src/main/java/com/metering/platform/aggregation/InputAggregator.java`
- `libs/aggregation-core/src/main/java/com/metering/platform/aggregation/MeasurementAggregator.java`
- `libs/aggregation-core/src/test/java/com/metering/platform/aggregation/InputAggregatorTest.java`
- `libs/aggregation-core/src/test/java/com/metering/platform/aggregation/MeasurementAggregatorTest.java`
- `libs/time-bucket-core/src/test/java/com/metering/platform/time/QuarterTimeBucketsTest.java`

### Non-executable artifacts already present

- Architecture documentation under `docs/architecture/`.
- ADR-0001 through ADR-0015 under `docs/decisions/`.
- Initial ClickHouse DDL drafts under `clickhouse/ddl/`.
- Initial event/reporting protobuf drafts under `proto/`.
- A placeholder `docker/README.md`; no Compose stack is implemented.

### Current legacy-compatibility harness milestone

- restores Java 17 toolchain and bytecode release after commit `02ab909`;
- adds `tests:legacy-compatibility` with test code and human-readable fixture
  resources only; its JAR task is disabled;
- adds five matching and two known-mismatch `LEGACY_CODE_VERIFIED` scenarios,
  plus three clearly separated `SPECIFICATION_ONLY` rollup/DST scenarios;
- adds one `LEGACY_DATABASE_EXPORT` scenario for Input `21202505169`, retaining
  2,304 raw readings and 1,484 stored quarter expectations unchanged;
- adds one `LEGACY_DATABASE_EXPORT` scenario for Measurement `21202505171`,
  retaining its dependency and 1,482 stored quarter expectations unchanged;
- adds `docs/compatibility/README.md` and
  `docs/compatibility/OPEN-DISCREPANCIES.md`;
- does not modify `InputAggregator`, `MeasurementAggregator`,
  `MeasurementRollupAggregator`, domain records, ClickHouse DDL, protobuf
  contracts, or runtime components.

### Current ClickHouse precision milestone

- adds the test-only Java 17 `tests:storage-contract` module with no production
  runtime dependencies and no published JAR;
- changes all five quality percentage fields in the hourly, daily, monthly,
  and yearly rollup DDLs to `Decimal(13, 10)`;
- adds a resource-level test that checks every affected DDL and rejects the
  obsolete two-decimal quality percentage contract; and
- leaves the 15-minute and rollup calculation code unchanged.

Exact additions and modifications in the current milestone are:

- `build.gradle.kts` and `settings.gradle.kts`;
- `tests/legacy-compatibility/build.gradle.kts`;
- six test-harness Java files under
  `tests/legacy-compatibility/src/test/java/com/metering/platform/compatibility`;
- twelve scenario directories under
  `tests/legacy-compatibility/src/test/resources/golden`;
- the supplied root `input_value_filtered.csv` and
  `input_value_aggregator.csv`, copied unchanged into test resources by the
  compatibility build;
- the supplied root `measurement_input.csv` and
  `measurement_value_aggregator.csv`, also copied unchanged into test
  resources;
- `docs/compatibility/README.md` and
  `docs/compatibility/OPEN-DISCREPANCIES.md`;
- this file and `docs/development/CURRENT_MILESTONE.md`.

The subsequent precision milestone additionally changes:

- `settings.gradle.kts`;
- the hourly, daily, monthly, and yearly Measurement rollup DDLs under
  `clickhouse/ddl`;
- `tests/storage-contract/build.gradle.kts` and
  `ClickHouseRollupQualityPrecisionTest.java`;
- `docs/architecture/10-quality-calculation.md` and
  `docs/architecture/14-storage-clickhouse.md`; and
- this file and `docs/development/CURRENT_MILESTONE.md`.

## Tests currently passing

The exact current command was run against the working tree based on `02ab909`
on 2026-07-24:

```bash
GRADLE_USER_HOME=/private/tmp/metering-aggregation-gradle-java17 \
  ./gradlew --no-daemon clean test
```

Result: `BUILD SUCCESSFUL`, 28 actionable Gradle tasks (26 executed, 2
up-to-date).

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `InputAggregatorTest` | 10 | 0 | 0 | 0 |
| `MeasurementAggregatorTest` | 16 | 0 | 0 | 0 |
| `MeasurementRollupAggregatorTest` | 19 | 0 | 0 | 0 |
| `QualityCalculatorTest` | 5 | 0 | 0 | 0 |
| `QuarterTimeBucketsTest` | 4 | 0 | 0 | 0 |
| `GoldenFixtureLoaderTest` | 2 | 0 | 0 | 0 |
| `LegacyGoldenCompatibilityTest` | 10 | 0 | 0 | 0 |
| `KnownLegacyInputMismatchTest` | 2 | 0 | 0 | 0 |
| `ClickHouseRollupQualityPrecisionTest` | 1 | 0 | 0 | 0 |
| **Total** | **69** | **0** | **0** | **0** |

The passing tests currently prove:

- inclusive aligned/outward-rounded quarter generation and reversed-range
  rejection;
- incremental Input interpolation, use of outside-range boundary readings,
  legacy decimal scale/rounding, initial-value representation, and absence of
  Input multiplicand application;
- non-incremental first-next selection and strict `< 15m` cutoff;
- Input/Measurement client and Input identity scoping and inclusive activity
  bounds;
- Automatic and multi-Input Measurement dependency behavior;
- dependency-specific sign/factor and high-precision `BigDecimal` behavior;
- non-incremental value/consumption and incomplete/interpolated quality;
- incremental `T+15m - T`, per-Input partial-data deltas, null consumption when
  no complete pair exists, and next-quarter activity filtering;
- all four 15-minute quality fields and the percentage helper; and
- Measurement-local timestamps plus DST-overlap disambiguation using UTC and
  timezone;
- hourly/daily/monthly/yearly rollup value and consumption statistics;
- incremental expected-point and non-incremental actual-row quality
  denominators with exact scale-10 non-terminating fractions; and
- Europe/Warsaw normal, spring-DST, autumn-DST/repeated-hour, leap-month, and
  normal/leap-year bucket boundaries and expected counts;
- independently derived legacy matches for incremental Input boundary
  interpolation/initial value, strict non-incremental selection, automatic
  non-incremental Measurement, multi-Input PLUS/MINUS/factor/partial behavior,
  and complete-pair incremental Measurement; and
- exact legacy database agreement for Input `21202505169`: all 1,484 scale-10
  values and all 257 interpolated flags generated from 2,304 raw readings;
- exact legacy database agreement for automatic incremental Measurement
  `21202505171`: all 1,482 values, consumptions, and four quality fields,
  calculated from the current verified Input rows;
- source-derived, green known-mismatch evidence for the single-reading
  incremental exception and aligned-minute/non-zero-second end rounding;
- fixture provenance validation and exact field-level comparison across Input,
  Measurement, and all four rollup granularities.

## Tests currently failing

There are no known failing tests: zero test failures and zero test errors in the
latest clean build.

Missing tests and unimplemented integration suites are listed below as
incomplete work; they must not be confused with tests that currently fail.

## Incomplete work

### Compatibility work still incomplete or unproven

- The checked-in golden suite covers five matching source-verified scenarios,
  two known source mismatches, and Input plus Measurement
  `LEGACY_DATABASE_EXPORT` scenarios. No `LEGACY_EXECUTION_EXPORT` is
  available. It is selected evidence rather than complete compatibility
  proof.
- The documented rollup denominator split (incremental expected points versus
  non-incremental `values_count`) conflicts with legacy response code, which
  divides quality sums by elapsed quarter points without a behaviour branch.
  The passing rollup fixtures remain specification-only.
- The documented fixed daily denominator of 96 across DST is implemented and
  tested by specification-only fixtures. Legacy source uses elapsed minutes,
  producing 92 and 100 points on Warsaw transition days; execution/database
  exports would confirm the database-to-API path.
- Raw range-edge behavior remains insufficiently covered: sub-second rounding,
  readings exactly on interpolation/gap boundaries, duplicate read times,
  before/after data bounds, and legacy single-reading incremental behavior.
- Legacy `AbstractInputCalculationService.calculateForSingle` can create an
  incremental quarter from one later reading, while current `InputAggregator`
  requires both boundaries. This verified source discrepancy is documented but
  intentionally not represented as a permanently failing CI test.
- Current legacy source and evolution `051.sql` contain four numeric
  Measurement quality ratios. Incomplete-pair fixtures are still needed to
  compare all four fields end to end.
- The quality behavior when dependencies have inconsistent/missing metadata is
  not specified by a compatibility test.
- No endpoint-specific quality filtering is implemented because no reporting
  endpoint exists.
- Input start/end filtering is implemented in the pure calculator, but
  deletion/orphan-removal and persisted out-of-range cleanup belong to future
  orchestration/storage adapters and do not exist.

### Platform work not implemented

- Kafka topics, serialization, ingress connectors, and canonical history
  writer.
- Flink live Input and Measurement jobs and managed metadata state.
- Bounded historical jobs and their separate concurrency/dependency controls.
- Metadata Projector and metadata-change reprocessing triggers.
- Object-storage current/versioned reading tables and retention enforcement.
- ClickHouse migration execution, repositories, writes, corrections,
  tombstone/replacement behavior, and query fixtures.
- Automatic dirty-bucket coalescing and hourly/daily/monthly/yearly refresh.
- Reporting Service, endpoint-specific filtering, reprocessing status, gRPC
  code generation, and asynchronous export service.
- Local Docker Compose environment, integration tests, performance tests, and
  old-vs-new end-to-end validation.

## Known technical and compatibility risks

| Risk | Evidence and impact |
|---|---|
| Specification fixtures can be mistaken for legacy proof | Three passing rollup/DST fixtures are deliberately `SPECIFICATION_ONLY`; the loader enforces classification counts and compatibility documentation states that they do not prove old behavior. |
| `InputMetadata.multiplicand` is retained but unused | The legacy-compatible current Input calculator does not apply it, while older architecture metadata/reprocessing documents still list it. Its lifecycle and whether it is obsolete, renamed, or used outside Input calculation need an explicit decision. |
| Quarter round-up differs from legacy at exact quarter minutes with seconds | Legacy rounds `00:15:30` to `00:15`; current code rounds it to `00:30`. A source-derived mismatch fixture and explicit compatibility decision are required. |
| DST denominator conflict | Fixed 96-point quality preserves a confirmed target rule, while legacy source divides by 92 or 100 elapsed points on Warsaw transition days. This changes reported quality. |
| Single-reading incremental Input mismatch | Legacy shared single-reading logic can emit a row less than 15 minutes before the only reading; current incremental logic emits none without both boundaries. A business decision is required before correction. |
| Legacy continuous quality mapping may lose fractions | SQL sums numeric quality fields, but `BaseContinuousAggregate` maps them as Java `long`. A fractional database/API export is needed to prove runtime conversion. |
| Incomplete-data quality/activity semantics may differ at boundaries | Incremental consumption counts only dependencies active at both endpoints. More legacy examples are required for start/end transitions, missing metadata, and interpolated endpoints. |
| Remaining draft schema/contract drift | Rollup quality percentage precision is now guarded as `Decimal(13, 10)`, but the SQL/protobuf drafts are not compiled or exercised against ClickHouse and may not yet represent null consumption or both local bucket boundaries correctly. |
| No persistence correction proof | Calculation functions are deterministic, but no current/versioned ClickHouse adapter exists to prove upsert, correction, deletion, or orphan-removal outcomes. |
| No distributed ordering/idempotency proof | Waiting until all required Input quarters are resolved, late-data recalculation, deduplication, and event ordering are architecture requirements only. |
| Build depends on Maven Central/Gradle distribution availability | The wrapper is checked in, but dependencies and Gradle 9.6.1 must be available in the configured Gradle cache or over the network. |
| Only unit-level scale has been exercised | The calculators repeatedly scan dependencies/readings and have no load, allocation, state-size, or million-entity performance evidence. Correctness should remain primary until compatibility is frozen. |
| Status text elsewhere is partially stale | `README.md` still says the repository is being initialized documentation-first, while executable calculation and compatibility modules now exist. |

## Important design decisions and reasons

| Decision | Reason |
|---|---|
| Preserve legacy business behavior before optimizing | It enables measurable migration equivalence and prevents infrastructure changes from silently changing client-visible results. |
| Keep calculation code pure Java and Java 17 compatible | The same deterministic logic can be unit-tested and reused by Flink live/historical jobs without framework coupling. |
| Apply sign/factor on `MeasurementInputDependency`, not on Input aggregation | One Input can participate in multiple Measurements with different signs and factors. Input aggregation must remain reusable and Measurement-specific multiplication must occur in `MeasurementAggregator`. |
| Calculate incremental consumption per Input pair | Subtracting two partial Measurement totals can introduce or remove Inputs between endpoints and invent consumption. Per-Input complete pairs preserve legacy incomplete-data behavior. |
| Retain base, initial, and final Input values | The target response can expose the intended business value while still supporting comparison with legacy intermediate storage conventions. |
| Use four detailed quality fields | Legacy APIs distinguish value/consumption and interpolated/incomplete dimensions; a generic field cannot safely replace endpoint-specific filtering. |
| Store UTC plus local Measurement time and timezone | UTC supplies unambiguous identity/order while local presentation preserves the Measurement contract, including repeated DST times. |
| Derive future rollups from 15-minute Measurement aggregates | It keeps one calculation source for compatibility and makes corrections/reprocessing deterministic. |
| Precompute hourly data in the target | Long hourly report ranges are valid and should not require repeated quarter scans at query time. This is an intentional representation/performance difference from legacy construction, not a calculation change. |
| Use ClickHouse instead of reproducing legacy Timescale tables | Storage and materialization technology may change as long as client-visible values, timestamps, quality, filtering, and inclusive range behavior remain compatible. Legacy table definitions and deletion mechanics should not be copied into the pure calculators. |

## Exact recommended next implementation steps

The compatibility harness and bounded ClickHouse rollup-quality precision
milestones are complete. The latter changes storage representation only; it
does not resolve any aggregation-rule conflict.

The smallest safe follow-up is a legacy evidence-expansion and decision
milestone:

1. add an incomplete incremental Measurement fixture covering the four
   numeric legacy quality fields;
2. add legacy-source expectations for sparse non-incremental and Warsaw DST
   rollups without replacing the existing target-rule fixtures;
3. obtain explicit business decisions for the two preserved Input mismatches
   and the rollup denominator conflicts;
4. after approval, make one production correction per bounded milestone;
5. then validate the full ClickHouse DDL/domain mapping, especially nullable
   consumption and local rollup end timestamps, before adding a database
   client or migration runner.

## Build and test commands

Use the checked-in wrapper from the repository root. A Java 17 toolchain is
required.

```bash
# Inspect included projects and selected Java toolchains
./gradlew --no-daemon -q projects javaToolchains

# Smallest current calculation-module suite
./gradlew --no-daemon :libs:aggregation-core:test

# Legacy compatibility fixtures
./gradlew --no-daemon :tests:legacy-compatibility:test

# Time-boundary and aggregation tests together
./gradlew --no-daemon \
  :libs:time-bucket-core:test \
  :libs:aggregation-core:test

# Required baseline/full verification
./gradlew --no-daemon clean test

# Review repository state and whitespace after edits
git status --short
git diff --check
git diff --stat
```

If the normal Gradle user home is unavailable in a restricted environment, the
verified equivalent is:

```bash
GRADLE_USER_HOME=/private/tmp/metering-aggregation-gradle-java17 \
  ./gradlew --no-daemon clean test
```

Dependency-boundary verification:

```bash
./gradlew :tests:legacy-compatibility:dependencies \
  --configuration testRuntimeClasspath
./gradlew :libs:aggregation-core:dependencies \
  --configuration runtimeClasspath
```

Do not disable tests, relax assertions, add the legacy repository to this
Gradle build, or copy legacy framework/persistence classes into production
calculation code.
