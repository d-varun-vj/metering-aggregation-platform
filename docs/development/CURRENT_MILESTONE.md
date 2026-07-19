# Current Milestone

## Status

15-minute compatibility closure implemented; awaiting review before starting rollup calculation work.

## Completed compatibility closure

- inspected the complete repository and compared the implementation with confirmed decisions;
- kept inclusive quarter generation and outward quarter-boundary rounding under test;
- added incremental Input boundary, gap/interpolation, initial-value, multiplicand, and client/input-scope tests;
- added strict non-incremental next-value cutoff tests;
- scoped Measurement Input aggregates by `client_id`;
- preserved legacy incremental Measurement consumption by summing only per-Input deltas with both quarter values;
- added activity-boundary, Automatic Measurement, all-four-quality-fields, timezone, and DST-overlap tests.

No Kafka, Flink, ClickHouse, Spring Boot, or Kubernetes dependency has entered the pure calculation modules.

## Immediate next objective

Add a pure-Java Measurement rollup calculation milestone before infrastructure integration. It must cover:

- hourly, daily, monthly, and yearly buckets derived directly from Measurement 15-minute aggregates;
- incremental quality divided by expected 15-minute points, including the legacy daily denominator of 96 across DST days;
- non-incremental quality divided by `values_count`;
- first value, consumption sum, min/max/average consumption, and values count;
- Measurement-timezone bucket boundaries;
- a separately testable, configurable live schedule whose initial grace period is `PT0M`.

## Completion evidence

- focused module tests pass;
- `./gradlew clean test` passes;
- no infrastructure dependency enters the pure calculation modules;
- behavior is documented;
- the diff contains no unrelated refactoring.
