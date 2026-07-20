# Metering Aggregation Platform — Implementation Status

> Verified on 2026-07-19 against repository commit
> `227e14de051fdfd1989074cc69e64580e9ad756c` (`Aggregator 15min validation`),
> the current source tree, Gradle configuration, test reports, architecture and
> decision documents, and all four commits in the repository history. The
> worktree was clean before this file was added.

## Executive status

The repository contains a working Java 17 pure-calculation foundation for
15-minute Input and Measurement aggregation plus hourly/daily/monthly/yearly
Measurement rollups. The four Gradle modules compile, and the current 54 unit
tests pass. The repository does **not** yet contain the
runtime platform shown in the target architecture: there are no Kafka/Flink
jobs, metadata projector, object-storage writer, ClickHouse adapters, reporting
service, reprocessing orchestrator, or end-to-end tests.

Compatibility remains the first priority. The current code covers the main
15-minute rules, including legacy per-Input incremental consumption and
dependency-owned Measurement sign/factor. It has not yet proved complete
legacy equivalence for every edge case or storage/API representation.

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
| `c4961f8` | 2026-07-18 | Added the Gradle wrapper/build, four pure-Java modules, initial domain/calculation code, unit tests, CI, ADR-0011 through ADR-0015, and implementation-step documents. |
| `84aa483` | 2026-07-19 | Added repository agent/development guidance and the current-milestone document. |
| `227e14d` | 2026-07-19 | Closed several 15-minute compatibility gaps and expanded Input, Measurement, quality, activity, timezone, DST-overlap, and quarter-boundary tests. |

The rollup milestone is currently an uncommitted working-tree change based on
`227e14d`. No commit or push has been performed.

## Current module dependency graph

```text
libs:domain-model       (no project dependencies)
libs:time-bucket-core   (no project dependencies)
libs:quality-core       (no project dependencies)

libs:aggregation-core
  api            -> libs:domain-model
  implementation -> libs:time-bucket-core
  implementation -> libs:quality-core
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
| Gradle/CI foundation | Four Java-library projects, wrapper, JUnit/AssertJ configuration, GitHub Actions build | Implemented |
| ClickHouse schemas | Initial SQL drafts for Input 15m and Measurement 15m/hour/day/month/year | Drafts only; no migration runner or database tests |
| API/event contracts | Initial protobuf drafts | Drafts only; no protobuf generation or service implementation |

The production/runtime components from the target architecture are not present
in `settings.gradle.kts`; only the four `libs` modules are included.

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

### Files changed by the latest committed compatibility pass (`227e14d`)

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

### Current uncommitted rollup milestone

- added `AggregationGranularity.java` and `MeasurementRollupAggregate.java`;
- added `MeasurementRollupAggregator.java` and
  `MeasurementRollupAggregatorTest.java`;
- extended `QualityCalculator.java` and `QualityCalculatorTest.java` with
  scale-aware quality division/minimum behavior;
- updated the quality, rollup, current-milestone, and implementation-status
  documents;
- did not modify Gradle files, existing 15-minute aggregators, time-bucket
  code, ClickHouse DDL, protobuf contracts, or runtime components.

## Tests currently passing

The exact current command was run against the working tree based on `227e14d`
on 2026-07-19:

```bash
GRADLE_USER_HOME=/private/tmp/metering-aggregation-gradle-home \
  ./gradlew --no-daemon clean test
```

Result: `BUILD SUCCESSFUL`, 18 actionable Gradle tasks (17 executed, 1
up-to-date).

| Test class | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `InputAggregatorTest` | 10 | 0 | 0 | 0 |
| `MeasurementAggregatorTest` | 16 | 0 | 0 | 0 |
| `MeasurementRollupAggregatorTest` | 19 | 0 | 0 | 0 |
| `QualityCalculatorTest` | 5 | 0 | 0 | 0 |
| `QuarterTimeBucketsTest` | 4 | 0 | 0 | 0 |
| **Total** | **54** | **0** | **0** | **0** |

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
  normal/leap-year bucket boundaries and expected counts.

## Tests currently failing

There are no known failing tests: zero test failures and zero test errors in the
latest clean build.

Missing tests and unimplemented integration suites are listed below as
incomplete work; they must not be confused with tests that currently fail.

## Incomplete work

### Compatibility work still incomplete or unproven

- There is no checked-in old-vs-new golden-data suite derived from the legacy
  `rhino-energy/aggregator` project.
- The documented rollup denominator split (incremental expected points versus
  non-incremental `values_count`) has not been reconciled by an executable
  legacy compatibility fixture. Prior source analysis found a possible conflict
  with the legacy continuous-aggregate response path, which appears to use
  elapsed expected quarter points more generally. This needs an explicit
  decision, not a silent implementation choice.
- The documented fixed daily denominator of 96 across DST is implemented and
  unit-tested. Legacy response-level behavior still needs a golden fixture and
  human confirmation because source arithmetic may expose 92/100 local
  quarter counts on transition days.
- ClickHouse DDL quality columns do not yet guarantee lossless storage of the
  scale-10 rollup percentages produced by the pure calculator.
- Raw range-edge behavior remains insufficiently covered: sub-second rounding,
  readings exactly on interpolation/gap boundaries, duplicate read times,
  before/after data bounds, and legacy single-reading incremental behavior.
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
| Documentation can lead implementation ahead of proven legacy behavior | The confirmed rollup denominator and DST rules are documented but have no calculator or compatibility fixture. Implementing them immediately could lock in an algorithmic mismatch. |
| `InputMetadata.multiplicand` is retained but unused | The legacy-compatible current Input calculator does not apply it, while older architecture metadata/reprocessing documents still list it. Its lifecycle and whether it is obsolete, renamed, or used outside Input calculation need an explicit decision. |
| Quarter round-up has an untested sub-second edge | `roundUpToQuarter` compares the rounded instant with the input truncated to seconds. An instant exactly on a quarter second but with non-zero nanoseconds is currently treated as aligned. |
| DST denominator ambiguity | Fixed 96-point quality preserves a confirmed target rule, but timezone-local days physically contain 92 or 100 quarters at DST transitions. This can diverge from a legacy bucket-level calculation. |
| Incomplete-data quality/activity semantics may differ at boundaries | Incremental consumption counts only dependencies active at both endpoints. More legacy examples are required for start/end transitions, missing metadata, and interpolated endpoints. |
| Draft schema/contract drift | ClickHouse rollup quality percentages are `Decimal(5, 2)`, which cannot retain scale-10 results; they need at least `Decimal(13, 10)`. SQL/protobuf drafts are not compiled or tested and may not yet represent null consumption or current timestamp behavior correctly. |
| No persistence correction proof | Calculation functions are deterministic, but no current/versioned ClickHouse adapter exists to prove upsert, correction, deletion, or orphan-removal outcomes. |
| No distributed ordering/idempotency proof | Waiting until all required Input quarters are resolved, late-data recalculation, deduplication, and event ordering are architecture requirements only. |
| Build depends on Maven Central/Gradle distribution availability | The wrapper is checked in, but dependencies and Gradle 9.6.1 must be available in the configured Gradle cache or over the network. |
| Only unit-level scale has been exercised | The calculators repeatedly scan dependencies/readings and have no load, allocation, state-size, or million-entity performance evidence. Correctness should remain primary until compatibility is frozen. |
| Status text elsewhere is partially stale | `README.md` still says the repository is being initialized documentation-first, while code now exists. `CURRENT_MILESTONE.md` calls 15-minute compatibility “closed” although golden legacy coverage and several edge cases remain unproved. |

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

The rollup calculation milestone is complete and is at a review gate. Do not
begin a runtime integration milestone until the current diff is reviewed.

The smallest safe follow-up is a ClickHouse schema/fixture precision milestone:

1. inspect every Measurement rollup quality and quality-sum column in
   `clickhouse/ddl/measurement_aggregate_hourly_current.sql`,
   `measurement_aggregate_daily_current.sql`,
   `measurement_aggregate_monthly_current.sql`, and
   `measurement_aggregate_yearly_current.sql`;
2. change the five percentage columns in each rollup table from
   `Decimal(5, 2)` to at least `Decimal(13, 10)` so the full range through
   `100.0000000000` is lossless, and review quality-sum scale if 15-minute
   source quality later moves beyond two decimals;
3. add DDL validation fixtures covering `33.3333333333`, `66.6666666667`, and
   `100.0000000000` before changing any adapter;
4. verify nullable consumption and statistic columns match the pure record;
5. update `docs/architecture/14-storage-clickhouse.md` and add an ADR if the
   storage precision decision changes a previously accepted schema contract;
6. keep persistence upsert/deletion/orphan-removal outside
   `InputAggregator`, `MeasurementAggregator`, and
   `MeasurementRollupAggregator`.

Separately, legacy golden fixtures are still required for the documented
non-incremental denominator and nominal DST denominator. Any mismatch must be
reported explicitly rather than silently changing this calculator.

## Build and test commands

Use the checked-in wrapper from the repository root. A Java 17 toolchain is
required.

```bash
# Inspect included projects and selected Java toolchains
./gradlew --no-daemon -q projects javaToolchains

# Smallest current calculation-module suite
./gradlew --no-daemon :libs:aggregation-core:test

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
GRADLE_USER_HOME=/private/tmp/metering-aggregation-gradle-home \
  ./gradlew --no-daemon clean test
```

Do not disable tests, relax assertions, add the legacy repository to this
Gradle build, or copy legacy framework/persistence classes into production
calculation code.
