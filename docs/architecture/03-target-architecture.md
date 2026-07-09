# Target Architecture

## High-level flow

```text
External devices/providers
  -> WebSocket / MQTT / REST polling ingress
  -> canonical Input reading event
  -> Kafka input.reading.live.v1
  -> canonical history writer
  -> object storage canonical_input_reading_current / versions
  -> Flink live Input aggregation
  -> ClickHouse input_aggregate_15m_current
  -> Kafka input.aggregate.15m.updated.v1
  -> Flink Measurement aggregation
  -> ClickHouse measurement_aggregate_15m_current
  -> automatic hourly/daily/monthly/yearly rollup refresh
  -> Reporting service
  -> consuming application / browser-facing API
```

## Metadata flow

```text
Master-data database
  -> Metadata Projector
  -> Kafka compacted metadata topics
  -> Ingress metadata cache
  -> Flink broadcast/keyed metadata state
```

## Historical migration flow

```text
Legacy historical reading store
  -> temporary backfill exporter
  -> Kafka input.reading.backfill.v1
  -> canonical history writer
  -> object storage canonical history
  -> Flink backfill aggregation
  -> ClickHouse aggregate tables
```

After migration, the old raw reading store is not used by the new platform.

## Historical reprocessing flow

Input-affecting reprocessing:

```text
object storage canonical_input_reading_current
  -> historical Input reprocessor
  -> input_aggregate_15m_current
  -> input rollups
  -> dependent Measurement reprocessing
  -> Measurement rollups
```

Measurement-only reprocessing:

```text
ClickHouse input_aggregate_15m_current
  -> historical Measurement reprocessor
  -> measurement_aggregate_15m_current
  -> Measurement rollups
```

## Component responsibilities

| Component | Responsibility |
|---|---|
| Ingress services | Receive provider data and create canonical Input readings. |
| Metadata Projector | Publish latest metadata projections and reprocessing triggers. |
| Canonical History Writer | Persist live/backfill readings into object storage. |
| Flink Input Aggregator | Build Input 15-minute aggregates. |
| Flink Measurement Aggregator | Build Measurement 15-minute aggregates from Input aggregates. |
| Rollup Aggregator | Refresh hourly/daily/monthly/yearly aggregates automatically. |
| Reprocessing Orchestrator | Batch, order, and throttle historical jobs. |
| Reporting Service | Expose aggregate query APIs over gRPC/streaming. |
| Export Service | Create downloadable reports from aggregate data. |
