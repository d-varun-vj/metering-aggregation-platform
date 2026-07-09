# Implementation Roadmap

## Build order

Do not build all services at once. Start with a thin vertical slice and pure calculation core.

## Milestone 1: repository and calculation core

Deliver:

- Gradle multi-module structure
- domain model library
- time bucket library
- quality calculation library
- aggregation core library
- unit tests for compatibility semantics

Test:

- inclusive quarter generation
- incremental Input interpolation
- non-incremental bounded next-value
- Measurement sign/factor formula
- incremental Measurement consumption
- non-incremental consumption
- four quality fields
- rollup denominator rules
- Measurement timezone timestamp conversion

## Milestone 2: local Docker platform

Deliver:

- Kafka
- Flink
- ClickHouse
- MinIO
- PostgreSQL simulator
- Kafka UI

## Milestone 3: ClickHouse DDL and reporting fixtures

Deliver:

- ClickHouse schemas
- Reporting gRPC proto
- reporting-service reading fixture data
- unary and streaming methods

## Milestone 4: live Input aggregator

Flow:

```text
input.reading.live.v1
  -> Flink Input aggregator
  -> input_aggregate_15m_current
  -> input.aggregate.15m.updated.v1
```

## Milestone 5: live Measurement aggregator

Flow:

```text
input.aggregate.15m.updated.v1
  -> Measurement aggregator
  -> measurement_aggregate_15m_current
  -> measurement.aggregate.15m.updated.v1
```

## Milestone 6: rollup aggregator

Refresh:

- hourly
- daily
- monthly
- yearly

with dirty-bucket coalescing.

## Milestone 7: Metadata Projector

Initial:

- polling/full snapshot

Later:

- CDC if needed

## Milestone 8: historical reprocessing orchestrator

Deliver:

- input concurrency 10
- measurement concurrency 10
- dependency ordering
- status tracking
- reprocessing events

## Milestone 9: backfill and canonical history

Deliver:

- backfill exporter
- canonical history writer
- MinIO/S3 object storage writes
- backfill aggregation

## Milestone 10: old-vs-new validation

Compare old and new results for selected Inputs/Measurements before scaling.

## First sprint recommendation

Build only:

1. repository structure
2. docs
3. protobuf skeletons
4. pure Java aggregation core
5. unit tests
6. ClickHouse DDL draft
7. Docker Compose skeleton
