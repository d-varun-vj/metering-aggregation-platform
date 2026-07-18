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
- Non-incremental Input bounded next-value selection.
- Initial value included in Input aggregate value.
- Measurement sign/factor formula.
- Automatic Measurement can use the same single-Input dependency model.
- Non-incremental Measurement `consumption = value`.
- Incremental Measurement `consumption_at_T = value_at_T+15m - value_at_T`.
- Four Measurement quality fields as percentages.
- Conservative `quality_percent = min(four quality fields)`.
- Measurement reporting timestamps include UTC and Measurement-local time.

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

## Next implementation steps

1. Add more golden tests from real old-vs-new samples.
2. Add rollup calculation core.
3. Add ClickHouse DDL validation fixtures.
4. Add reporting protobuf contracts.
5. Add Docker Compose services.
