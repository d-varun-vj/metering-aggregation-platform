# Step 001: Aggregation Core Skeleton

This step adds the first executable foundation for the aggregation platform.

## Modules

```text
libs/domain-model
libs/time-bucket-core
libs/quality-core
libs/aggregation-core
```

## Purpose

The goal is to reproduce the existing aggregation semantics in pure Java before adding Kafka, Flink, ClickHouse, or object storage.

## Covered behaviours

- Inclusive `[from, to]` 15-minute timestamp generation.
- Incremental Input interpolation.
- Incremental Input interpolation using readings outside the requested range.
- Input interpolation-gap flagging based on the expected reporting interval.
- Non-incremental Input bounded next-value selection.
- Strict rejection of a non-incremental reading exactly 15 minutes after a quarter.
- Initial value included in Input aggregate value.
- Input base, initial, and final values retained separately for validation.
- Measurement sign/factor formula.
- Automatic Measurement can use the same single-Input dependency model.
- Non-incremental Measurement `consumption = value`.
- Incremental Measurement `consumption_at_T = value_at_T+15m - value_at_T`.
- For incomplete data, incremental consumption preserves the legacy per-Input rule: only Inputs with values at both T and T+15m contribute a delta.
- Input aggregates are scoped to the Measurement `client_id`.
- Four Measurement quality fields as percentages.
- Conservative `quality_percent = min(four quality fields)`.
- Measurement aggregate timestamps include UTC, Measurement-local time, and timezone, including DST-overlap coverage.

## Deliberate limitations

This is not the final production implementation. The first skeleton intentionally avoids:

- Kafka integration.
- Flink runtime code.
- ClickHouse writes.
- Object storage reads.
- Metadata Projector implementation.
- Full current API response compatibility.

Those will be added after the calculation core has enough tests to protect business behaviour.

## How to run locally

With Gradle installed:

```bash
gradle test
```

If using an IDE, import the repository as a Gradle project and run the unit tests.

## Subsequent work completed

1. Added database-export and source-verified old-vs-new golden samples.
2. Added the rollup calculation core and aligned its denominator/DST behavior
   through ADR-0016.
3. Added ClickHouse DDL contract tests and the lossless decimal decision in
   ADR-0017.
4. Added reporting protobuf drafts using plain decimal strings.

Runtime adapters and Docker-based integration remain future milestones.
