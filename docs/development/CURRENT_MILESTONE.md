# Current Milestone

## Status

Legacy golden-compatibility test harness, first verified fixtures, and the
bounded ClickHouse rollup-quality precision contract are implemented.
Compatibility is proven only for five selected source-derived scenarios plus
supplied legacy Input and Measurement database exports. No runtime adapter or
event-flow milestone has started.

## Completed scope

- added the test-only Java 17 module `tests:legacy-compatibility`;
- disabled its JAR task so it does not publish a production artifact;
- depended only on the four pure calculation libraries plus the repository's
  existing JUnit 5 and AssertJ test dependencies;
- added a JDK-only properties/TSV fixture loader plus direct legacy Input CSV
  database-export loading;
- added exact ordered comparison helpers with field-level differences,
  null-versus-zero detection, numeric `BigDecimal` comparison, and exact
  scale checks where scale-10 compatibility is required;
- added fixture provenance validation;
- restored the root shared-library toolchain and bytecode target from Java 21
  to Java 17, as required for Flink-reusable shared modules;
- documented fixture creation, provenance, current validation progress, and
  open discrepancies under `docs/compatibility`;
- left all production calculation classes, domain records, protobuf contracts,
  and legacy source unchanged.

The subsequent storage-contract milestone:

- added the test-only Java 17 module `tests:storage-contract`, with its JAR
  task disabled and no production dependencies;
- changed the five rollup quality percentage columns in every hourly, daily,
  monthly, and yearly ClickHouse DDL from `Decimal(5, 2)` to
  `Decimal(13, 10)`;
- retained the rollup quality sums as `Decimal(18, 6)`, which is lossless for
  the current two-decimal 15-minute quality contract; and
- added a focused resource-level contract test for all four rollup DDL files.

## Fixture inventory

| Provenance | Count |
|---|---:|
| `LEGACY_EXECUTION_EXPORT` | 0 |
| `LEGACY_DATABASE_EXPORT` | 2 |
| `LEGACY_CODE_VERIFIED` | 7 |
| `SPECIFICATION_ONLY` | 3 |
| **Total** | **12** |

The legacy-code-verified fixtures cover:

1. incremental Input boundary readings, scale-10 interpolation, inclusive
   range, and stored-versus-business initial value;
2. non-incremental strict next-value selection, including rejection at exactly
   15 minutes and absent-row missingness;
3. Automatic non-incremental Measurement sign/factor, value, consumption, and
   complete quality;
4. Virtual non-incremental Measurement with PLUS/MINUS, distinct factors,
   partial Input data, interpolation, and detailed quality; and
5. incremental Measurement with an extra next point, complete per-Input
   deltas, and dependency sign/factor.

All five match the current pure-Java aggregation core exactly.

The database-export fixture covers incremental Input `21202505169` across
2,304 raw readings and 1,484 consecutive stored quarter rows. All stored
scale-10 values and all interpolation flags match. The flags independently
establish a 600-second reporting interval: 257 rows are interpolated because
their bounding gaps are 901 or 902 seconds, strictly greater than the legacy
900-second threshold.

The second database-export fixture validates automatic incremental
Measurement `21202505171`, whose only dependency is Input `21202505169` with
`PLUS` sign and factor `1`. The harness first recalculates and compares all
1,484 Input quarters, then uses those calculated rows to compare 1,482
Measurement quarters. All values, `T+15m - T` consumptions, and four quality
fields match. The export includes 257 zero value-interpolation ratios, 514
half-quality consumption-interpolation ratios, and complete quality for every
current/next pair.

Two further code-verified fixtures preserve known unresolved differences:

1. the legacy shared single-reading branch emits a `00:00` incremental row
   from a sole `00:10` reading, while the current calculator emits no row;
2. legacy rounds a range end of `00:15:30` to `00:15`, while the current core
   emits an additional `00:30` quarter.

`KnownLegacyInputMismatchTest` confirms that the standard comparator detects
both differences and separately asserts the exact current output. These are
not counted as successful compatibility matches.

The normal-day, Warsaw spring-DST, and Warsaw autumn-DST rollup fixtures are
`SPECIFICATION_ONLY`. They validate the harness and confirmed target rules but
are not counted as old-versus-new compatibility evidence because they were not
derived from a legacy execution or database export. The legacy checkout does
contain continuous-aggregate SQL and response calculation code; that source
exposes denominator conflicts recorded below.

## Open compatibility questions

- Legacy `AbstractInputCalculationService.calculateForSingle` can emit an
  incremental quarter from one later reading within 15 minutes; current
  `InputAggregator` requires both interpolation boundaries.
- Legacy end-range rounding ignores seconds when the minute is already on a
  quarter, whereas the current core advances to the next quarter.
- Legacy rollup response code uses elapsed 15-minute points for every
  Measurement behaviour. This conflicts with the documented non-incremental
  `values_count` denominator.
- Legacy elapsed-time rollup denominators are 92 and 100 on Europe/Warsaw
  spring and autumn transition days. This conflicts with the documented fixed
  denominator of 96.
- Partial-bucket endpoint conventions, duplicate raw-reading tie-breaking, and
  fractional continuous-aggregate quality mapping through legacy `long`
  fields still require execution or database evidence.

These are recorded with exact sources and decision options in
`docs/compatibility/OPEN-DISCREPANCIES.md`. No new rule was selected in this
milestone.

## Completion evidence

```text
:tests:legacy-compatibility:test  BUILD SUCCESSFUL
:tests:storage-contract:test      BUILD SUCCESSFUL
./gradlew clean test             BUILD SUCCESSFUL
```

The clean build executed 69 tests with zero failures, errors, or skips:

- existing pure calculation tests: 54;
- fixture-loader/provenance tests: 2;
- matching golden scenario comparisons: 10;
- known-mismatch evidence tests: 2; and
- ClickHouse rollup quality precision contract tests: 1.

Resolved dependency reports show:

- `domain-model`, `time-bucket-core`, and `quality-core` have empty production
  runtime classpaths;
- `aggregation-core` has only the other pure project modules at runtime;
- `legacy-compatibility` has only the four project modules, JUnit, AssertJ, and
  their test support dependencies;
- `storage-contract` has an empty production runtime classpath and only the
  shared JUnit/AssertJ dependencies on its test classpath;
- no Spring, Flink, Kafka, SQS, ClickHouse client, JPA/Hibernate, Jackson, or
  Lombok dependency is present.

## Review gate and recommended next milestone

Do not claim complete legacy compatibility and do not begin runtime platform
implementation from this milestone.

The ClickHouse rollup-quality precision follow-up is complete. It did not
select or change an aggregation denominator, DST rule, or legacy mismatch.

The smallest safe next milestone is legacy evidence reconciliation:

1. add incomplete incremental Measurement quality fixtures using the four
   numeric legacy quality fields now present in source;
2. add separate legacy rollup expectations for normal, sparse
   non-incremental, spring-DST, and autumn-DST cases;
3. obtain explicit decisions on the two preserved Input mismatches and the
   rollup denominator conflicts;
4. correct one production behavior at a time in separately approved
   milestones.

After those decisions, the next storage milestone should validate the entire
ClickHouse DDL against the domain records, including nullable consumption and
both local rollup boundaries, before adding a ClickHouse client or migration
runner.
