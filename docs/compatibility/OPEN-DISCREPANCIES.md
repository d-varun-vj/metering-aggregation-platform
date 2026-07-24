# Open Legacy Compatibility Discrepancies

This document records source-level differences and unavailable evidence found
while creating the first golden-compatibility fixtures. It does not select new
business rules and does not authorize changes to production calculators.

## D-001 — Incremental Input with exactly one raw reading

### Legacy source

- `aggregator/src/main/java/energy/rhino/aggregator/calculation/input/AbstractInputCalculationService.java`
- class `AbstractInputCalculationService`
- methods `calculateQuarters`, `calculateForSingle`, and `isWithinQuarter`
- corroborating source:
  `AbstractInputCalculationServiceTest.singleValue`

### Legacy result

When the entire supplied raw-reading list contains exactly one reading, both
incremental and non-incremental calculators use the shared single-reading
branch. A quarter at or before the reading receives that reading's value when
the whole-second distance is strictly less than 15 minutes. The row is marked
`interpolated=false`.

### Current result

`InputAggregator.aggregateIncremental` requires a reading at or before and a
reading at or after each quarter. With one reading after a quarter, the
previous boundary is absent and no incremental Input row is produced.

### Current documented decision

Documentation describes incremental Input as linear interpolation between
previous and next boundary readings. It does not describe the legacy
single-reading exception.

### Impact

A recalculation window that obtains exactly one raw reading can produce a
legacy Input quarter where the new calculator produces no row. Downstream
Measurement value, consumption, and quality may consequently differ.

### Preserved evidence

`incremental-input-single-reading-known-mismatch` records the source-derived
legacy row and `KnownLegacyInputMismatchTest` proves that the current
calculator returns no row. The mismatch is visible in green CI without
changing either expectation.

### Decision options

1. Preserve the legacy single-reading exception in `InputAggregator`.
2. Confirm that the target reading-fetch layer always supplies enough boundary
   data, making the legacy branch unreachable in production.
3. Intentionally reject the legacy exception and document a migration
   difference.

No option is selected in this milestone.

## D-002 — Four numeric Measurement quality fields need an incomplete-pair fixture

### Legacy source

- `IncrementalMeasurementDataAggregator.calculateMeasurementQuarterData`
- `NonIncrementalMeasurementDataAggregator.calculateMeasurementQuarterData`
- `AbstractMeasurementDataAggregator.getQuality`
- `MeasurementValueQuarter`
- SQL evolutions `persistence/src/main/resources/sql/evolutions/034.sql` and
  `051.sql`

### Legacy result

The current legacy calculator emits four numeric ratios:

- `interpolatedQuality`;
- `incompleteQuality`;
- `consumptionInterpolatedQuality`;
- `consumptionIncompleteQuality`.

Incremental consumption quality counts current and next points. Evolution
`051.sql` removes the old four boolean columns and adds the two numeric
consumption-quality columns. `MeasurementValueQuarter` persists all four
numeric ratios.

### Current result

`MeasurementAggregate15m` contains the same four dimensions as percentages.
For incremental consumption, the new calculator also uses current and next
points.

### Current documented decision

The current documented decision agrees with the legacy calculator after
normalizing ratios `0..1` to percentages `0..100`.

### Impact

The prior two-ratio discrepancy was based on incomplete source inspection and
is resolved. A checked-in incomplete incremental fixture is still required to
prove the new calculation row-for-row against the four legacy formulas.

The `measurement-21202505171-database-export` scenario now proves all four
fields across 1,482 complete current/next Input pairs, including 257 degraded
value-interpolation quarters and 514 half-quality consumption-interpolation
quarters. It contains no missing Input endpoint, so incomplete-pair behavior
remains the open portion of this item.

### Decision options

1. Add a `LEGACY_CODE_VERIFIED` incomplete incremental fixture using the four
   calculator formulas and corroborating legacy tests.
2. Prefer a database/API export as additional end-to-end evidence when one is
   available.
3. Separately trace which detailed field each legacy endpoint exposes.

No option is selected in this milestone.

## D-003 — Legacy rollup quality denominator conflicts with confirmed decisions

### Legacy source search

The local legacy checkout contains:

- `create_day_view.sql`, `create_month_view.sql`, and `create_year_view.sql`;
- `AggregatedMeasurementValueAggregator.aggregate` and `dataPoints`;
- `ContinuousAggregateApiFacadeImpl.getMeasurementContinuousAggregates`;
- the quarter/day/month/year aggregate fetch strategies.

### Legacy result

The SQL views calculate `FIRST(value, read_time)`, consumption statistics,
`COUNT(*) AS values_count`, and all four quality sums. Response construction
divides value quality sums by elapsed quarter points:

```text
ChronoUnit.MINUTES.between(timeFrom, timeTo) / 15
```

It does not branch on incremental versus non-incremental behaviour. A complete
Warsaw spring day therefore has denominator 92 and an autumn day has 100.

### Current result

The pure-Java rollup core instead uses:

- expected nominal points for incremental Measurements;
- `valuesCount` for non-incremental Measurements;
- a fixed daily expected count of 96 across DST;
- latest Measurement timezone for bucket boundaries.

### Current documented decision

The current result matches the confirmed architecture documents but not the
legacy response denominator visible in source.

### Impact

The three checked-in rollup scenarios remain `SPECIFICATION_ONLY`. Source is
now sufficient to derive separate legacy expectations, but database/API
exports are still valuable because legacy numeric sums are mapped through
Java `long` fields.

### Decision options

1. Change the documented/current denominator to the legacy elapsed-point rule.
2. Keep the documented target rule and record an intentional migration
   difference.
3. Obtain legacy database/API exports before selecting either rule, especially
   for sparse non-incremental and DST buckets.

No option is selected in this milestone.

## D-004 — Duplicate raw readings lack a deterministic tie-breaker

### Legacy source

- `InputValueRepository.findInputValues`
- `IncrementalInputCalculationServiceImpl.calculateForMultiple`
- `NotIncrementalInputCalculationServiceImpl.calculateForMultiple`

### Legacy result

Raw readings are ordered by `read_time` only. No secondary key selects among
duplicates sharing a timestamp. Java sorting does not establish which database
row arrived first.

### Current result

The new calculator preserves encounter order for equal timestamps but receives
an in-memory list whose upstream ordering contract is not yet defined.

### Impact

A duplicate-time golden expectation would invent determinism absent from the
available legacy source.

### Decision options

1. Prove the effective legacy database order using an export.
2. Define an explicit canonical-reading version/tie-break rule as an
   intentional ingestion decision.
3. Reject unresolved duplicate current readings before aggregation.

No option is selected in this milestone.

## D-005 — End-range rounding differs at aligned quarter minutes with seconds

### Legacy source

- `TimeRoundingUtility`
- `CalculationUtil.interpolate`
- Input calculators using `ChronoUnit.SECONDS`

### Legacy result

`TimeRoundingUtility.roundUpToQuarter` calculates the rounded minute without
considering seconds or nanoseconds, then clears both. For example,
`00:15:30` rounds to `00:15:00`.

### Current result

`QuarterTimeBuckets.roundUpToQuarter` treats non-zero seconds as evidence that
the timestamp is not aligned. `00:15:30` therefore rounds to `00:30:00`. It
does treat `00:15:00.500` as aligned because it compares with an Instant
truncated to seconds.

### Impact

An inclusive range ending at `00:15:30` produces an extra `00:30` quarter in
the new core. Sub-second gap/cutoff behavior still lacks an execution fixture,
although both calculators use whole seconds for those distances.

### Preserved evidence

`input-range-aligned-minute-seconds-known-mismatch` records the two legacy
quarters and `KnownLegacyInputMismatchTest` proves that the current calculator
adds `00:30`. The mismatch remains explicit while the decision options below
are unresolved.

### Decision options

1. Preserve legacy minute-only command rounding.
2. Prove that adapters always pre-normalize command timestamps, making the
   pure-core difference unreachable.
3. Intentionally keep exact-Instant ceiling behavior and document the changed
   quarter range.

No option is selected in this milestone.

## D-006 — Fractional continuous-quality mapping through legacy `long` fields

### Legacy source

The materialized-view SQL sums numeric quality ratios. However,
`BaseContinuousAggregate` maps the four sum columns to Java `long` fields,
while `ContinuousAggregate` represents them as `BigDecimal`.

### Current result

`MeasurementRollupAggregator` keeps quality sums as `BigDecimal`. It omits a
null contribution, matching SQL `SUM`/legacy `safeAdd` null arithmetic.

### Impact

Null-as-zero contribution behavior is source-resolved. Runtime conversion of
a fractional SQL sum such as `0.5` into a legacy Java `long` remains unproved;
it could truncate, round, or fail depending on persistence conversion.

### Decision options

1. Obtain a legacy database/API export containing a fractional quality sum.
2. Run the relevant legacy persistence integration test against PostgreSQL /
   Timescale.
3. Treat the declared SQL numeric value as authoritative only after explicitly
   accepting that this may correct a legacy persistence-mapping defect.

No option is selected in this milestone.
