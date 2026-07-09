# Flink Aggregation Model

## Principle

Flink performs aggregation. It should cache metadata in managed state and must not call the master-data database per event.

## Java version

Flink jobs use Java 17.

## Live Input Aggregator

Consumes:

- input.reading.live.v1
- md.input.v1
- md.metering-point-type.v1
- md.quality-policy.v1

Key:

```text
client_id + input_id
```

Responsibilities:

- dedupe canonical readings
- detect correction
- apply current Input metadata
- build 15-minute Input aggregates
- preserve incremental/non-incremental semantics
- write ClickHouse input_aggregate_15m_current
- emit input.aggregate.15m.updated.v1

## Live Measurement Aggregator

Consumes:

- input.aggregate.15m.updated.v1
- md.measurement.v1
- md.measurement-dependency.v1
- md.input-to-measurement-index.v1

Key:

```text
client_id + measurement_id + read_time
```

Responsibilities:

- find dependent Measurements for changed Inputs
- wait for corresponding Input 15-minute aggregates
- calculate Measurement value and consumption
- calculate four quality fields
- write ClickHouse measurement_aggregate_15m_current
- emit measurement.aggregate.15m.updated.v1

## Metadata state

Use Broadcast State for moderate-size metadata. Use Keyed State for runtime aggregation state.

For very large dependency graphs, benchmark a partitioned/keyed metadata representation for input-to-measurement index to avoid broadcasting too much data.

## Historical jobs

Historical jobs load the latest metadata snapshot at job start and use it consistently for that run.

If metadata changes while a historical job is running, another reprocessing request should be created.

## Grace period

Initial live aggregation grace period:

```text
0 minutes
```

A bucket is processed as soon as its 15-minute boundary is reached. Future configuration may add a grace period.

If a late reading arrives after the first aggregate version:

```text
update Input 15m
update dependent Measurement 15m
refresh rollups
```
