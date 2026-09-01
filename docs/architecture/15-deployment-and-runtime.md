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

## ClickHouse connection management

`services:reporting-runtime` owns managed HikariCP `7.1.0` JDBC pools and
injects connections into `adapters:clickhouse-reporting`. The calculation
libraries and adapter remain independent of a concrete pool implementation.

`DataSourceConnectionProvider` is the completed JDK-only bridge from a
runtime-owned `javax.sql.DataSource` to the adapter's `SqlConnectionProvider`.
It borrows connections but does not configure or close the DataSource itself.

The runtime foundation provides distinct read/write pools, explicit lifecycle,
pool utilization snapshots, a `SELECT 1` health check proven against pinned
ClickHouse, and configuration from `REPORTING_CLICKHOUSE_READ_*` /
`REPORTING_CLICKHOUSE_WRITE_*` variables. The write connection details can use
the read endpoint while retaining separate capacity limits. The hosting service
must provide:

- externally configurable pool size and acquisition/idle/lifetime timeouts;
- TLS, credentials, validation, startup, and graceful shutdown handling;
- OpenTelemetry export for pool utilization, acquisition latency, timeout, and
  failure metrics;
- bounded batch and query concurrency; and
- integration/load evidence for expected report and historical-write pressure.

Read and write pools prevent historical or rollup writes from exhausting
reporting capacity. Production defaults must be selected from ClickHouse-backed
load evidence and recorded with their deployment configuration.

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
- ClickHouse pool active/idle/pending connections
- ClickHouse connection acquisition latency and timeout count
- reprocessing status
- per-client cost/usage
