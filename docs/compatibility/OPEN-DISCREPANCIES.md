# Legacy Compatibility Resolutions and Remaining Evidence Limits

The previously open source-level discrepancies were resolved on 2026-07-24
in favor of behavior visible in the read-only legacy source and supplied
database exports. ADR-0016 records the rollup decision and ADR-0017 the decimal
contract. This remains selected-scenario evidence, not a claim that every
legacy API permutation is equivalent.

## Resolved items

### D-001 — Incremental Input with exactly one raw reading

`AbstractInputCalculationService.calculateQuarters`, `calculateForSingle`, and
`isWithinQuarter` route a one-reading list through a shared branch for both
behaviours. The new `InputAggregator` now emits the reading for a quarter at or
before it when the whole-second distance is strictly below 900, with
`interpolated=false`. The formerly known-mismatch fixture is now a passing
`LEGACY_CODE_VERIFIED` golden comparison.

Example: one reading `42 @ 00:10` and requested quarter `00:00` produces
`42`, not an absent row.

### D-002 — Four quality fields and incomplete incremental pairs

`IncrementalMeasurementDataAggregator.calculateMeasurementQuarterData` and
`AbstractMeasurementDataAggregator.getQuality` prove all four ratios. The new
fixture `incremental-measurement-incomplete-pair` verifies normalized scale-10
percentages when A is `100 -> 110` and B is `missing -> 50`: value `100`,
consumption `10`, value qualities `50%`, and consumption qualities `75%`.
Consumption is the per-Input A delta; B does not invent a cross-endpoint delta.

### D-003 — Rollup denominator and DST

`AggregatedMeasurementValueAggregator.dataPoints` uses elapsed zoned minutes
divided by 15 and never branches on Measurement behaviour. The new rollup core
uses that rule for incremental and non-incremental buckets. Source-verified
normal, Warsaw spring, and Warsaw autumn fixtures now pass with daily
denominators 96, 92, and 100.

### D-004 — Duplicate readings

`InputValueRepository.findInputValues` orders only by `read_time`; the legacy
system has no deterministic winner for conflicting duplicate timestamps. The
new canonical boundary therefore treats equal duplicates as idempotent and
rejects conflicting values. This is an intentional canonical-data invariant,
not an invented aggregation winner.

### D-005 — Minute-only range rounding

`TimeRoundingUtility.roundUpToQuarter` examines minutes only and clears seconds
and nanoseconds. `QuarterTimeBuckets` now matches it. A range ending at
`00:15:30` ends at `00:15`, not `00:30`; the former mismatch fixture is now a
passing golden comparison.

### D-006 — Fractional materialized quality sums

The legacy day/month/year SQL sums numeric ratios, while
`BaseContinuousAggregate` maps those columns to `long` before
`ContinuousAggregateMapper` creates `BigDecimal` values. Compatibility
therefore preserves truncation toward zero for client-visible day/month/year
percentage numerators. Exact percentage sums remain available in the new
rollup record. Hourly stays exact because legacy hourly responses use quarter
rows.

Example: one materialized 50% contribution is legacy ratio sum `0.5`, mapped
to long `0`, so its day response percentage is `0`, while the new exact sum
field still records `50.0000000000`.

## Remaining evidence limits

- The checked-in database exports cover one incremental Input and one
  automatic incremental Measurement dependency (`PLUS`, factor `1`). Other
  sign/factor/missing cases are source-verified fixtures rather than RDS/API
  exports.
- No legacy rollup database or API export is checked in. Rollup fixtures are
  independently derived from production SQL, entity mappings, mappers, and
  response calculations.
- Partial requested buckets and mixed quarter/day/month/year edge-fetch plans
  have been traced but do not yet have golden API exports.
- Legacy all-null continuous consumption can encounter null-sensitive
  min/max code. The new rollup returns null sum/min/max/average; this preserves
  the only representable business result rather than reproducing a possible
  legacy exception.
- Null 15-minute quality contributions are not produced by the legacy
  calculators. The legacy response accumulator treats null aggregate sums as
  zero; the new rollup does the same defensively.
- Sub-second gap and cutoff arithmetic is source-aligned through whole-second
  `ChronoUnit.SECONDS`/`Duration.getSeconds` behavior but lacks an execution or
  database-export fixture.

These limits should guide later evidence expansion. They do not block the next
bounded implementation milestone and must not be used to silently change the
calculation rules above.
