# ADR-0016: Preserve Legacy-Visible Rollup Quality

## Status

Accepted

## Context

Early target documentation split higher-granularity quality denominators by
Measurement behaviour: nominal expected points for incremental Measurements
and `values_count` for non-incremental Measurements. It also fixed every daily
denominator at 96.

The legacy response path does neither. `AggregatedMeasurementValueAggregator`
method `dataPoints` divides the elapsed minutes between `ZonedDateTime` bucket
boundaries by 15 and has no Measurement-behaviour branch. Consequently Warsaw
spring and autumn days use 92 and 100. The day/month/year Timescale SQL sums
quality ratios as numeric values, while `BaseContinuousAggregate` declares
those mapped sums as Java `long`; the mapper therefore exposes integral sums
to the response accumulator.

## Decision

- Use elapsed timezone-aware 15-minute points for rollup quality of both
  incremental and non-incremental Measurements.
- Preserve 92/100 denominators on Europe/Warsaw DST transition days.
- Preserve the day/month/year integral materialized-quality-sum conversion in
  client-visible percentages during compatibility.
- Retain the exact scale-10 percentage sums separately in the new rollup
  record and storage schema.
- Keep hourly quality exact because the legacy hourly response is assembled
  from quarter rows rather than a materialized hourly entity.

## Consequences

- Sparse non-incremental buckets no longer report quality against
  `values_count`; missing quarters reduce quality.
- The former fixed-96 DST rule is superseded by verified legacy source.
- A fractional day/month/year materialized quality sum can truncate before
  percentage division, matching the legacy visible response even though the
  exact sum is retained for diagnostics and future migration choices.
- Golden fixtures cover normal, spring-DST, and autumn-DST buckets.

