# Current Milestone

## Status

Pure-Java Measurement rollup calculation core implemented; awaiting review.
No runtime, persistence, or event-flow milestone has started.

## Completed scope

- added immutable hourly/daily/monthly/yearly rollup domain types;
- grouped Measurement 15-minute rows by local calendar period using the latest
  Measurement timezone while retaining UTC and local bucket boundaries;
- filtered by client, Measurement, and inclusive source range and returned
  ordered non-empty buckets only;
- calculated first value, nullable consumption sum, first consumption by time,
  min/max, scale-10 average divided by `values_count`, and actual row count;
- stored all four quality sums and calculated all four authoritative rollup
  quality percentages;
- used nominal incremental expected points (4, 96, days times 96) and actual
  `values_count` for non-incremental Measurements;
- preserved scale-10 `HALF_UP` rollup arithmetic and bounded quality to 0–100;
- covered normal Europe/Warsaw time, spring DST, autumn DST, repeated local
  hours, leap February, and normal/leap years;
- left Input/Measurement 15-minute calculation, Gradle structure, and
  ClickHouse DDL unchanged.

No Spring, Flink, Kafka, SQS, ClickHouse client, JPA/Hibernate, Jackson, or
Lombok dependency entered the pure calculation modules.

## Review gate

Do not begin the next milestone until this rollup contract and its tests are
reviewed. The next storage milestone must first update ClickHouse rollup
quality percentage columns from `Decimal(5, 2)` to at least
`Decimal(13, 10)` so scale-10 values are not truncated or rounded.

## Completion evidence

- `:libs:time-bucket-core:test` passes;
- `:libs:quality-core:test` passes;
- `:libs:aggregation-core:test` passes;
- `./gradlew clean test` must pass after the final documentation update;
- the diff contains no runtime framework or unrelated refactoring.
