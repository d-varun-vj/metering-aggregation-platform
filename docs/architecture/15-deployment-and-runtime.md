# Deployment and Runtime

## Local Docker E2E

Local services:

- PostgreSQL master-data simulator
- Kafka
- Kafka UI
- Flink JobManager
- Flink TaskManagers
- ClickHouse
- MinIO
- MQTT broker
- metadata-projector
- canonical-history-writer
- backfill-exporter
- websocket-ingress
- mqtt-ingress
- rest-poller
- live-input-aggregator
- live-measurement-aggregator
- rollup-aggregator
- reporting-service
- export-service

## Cloud mapping

| Local | Cloud |
|---|---|
| PostgreSQL simulator | Existing RDS master-data DB |
| Kafka | MSK / Confluent Cloud / Kafka |
| Flink containers | Managed Flink or Flink on Kubernetes |
| ClickHouse container | ClickHouse Cloud or replicated ClickHouse |
| MinIO | S3/GCS/Azure Blob |
| Docker Compose | Kubernetes |
| local secrets | Secrets Manager / Vault |

## Java versions

Flink jobs:

```text
Java 17
```

Other services:

```text
latest stable Java and Spring Boot compatible with dependencies
```

Shared aggregation libraries should target Java 17 compatibility so Flink jobs can reuse them.

## Observability

Use OpenTelemetry for traces/metrics/log correlation.

Track:

- live ingestion lag
- Kafka lag
- Flink checkpoint status
- aggregate freshness
- late readings
- corrections
- historical job queue depth
- ClickHouse insert latency
- ClickHouse query latency
- reprocessing status
- per-client cost/usage
