# Metering Aggregation Platform

This repository contains the pure-Java compatibility calculation foundation
and documents the remaining production-ready enterprise IoT / utility metering
aggregation platform.

The platform collects readings from utility devices, converts them into canonical Input readings, stores canonical historical readings cheaply, computes 15-minute Input aggregates, computes Measurement aggregates from Input aggregates, automatically refreshes hourly/daily/monthly/yearly rollups, and serves reporting data from precomputed aggregates.

## Current design status

Java 17 modules currently implement Input and Measurement 15-minute
aggregation and Measurement hourly/daily/monthly/yearly rollups. A test-only
golden harness compares 13 scenarios with legacy source-derived or database
export expectations. The reporting protobuf now generates a Java 17 contract
artifact, and executable contract tests run all six DDLs against pinned
ClickHouse `26.4.4.38`. A stateless Java 17 JDBC boundary now writes the six
aggregate tables with prevalidated batches and serves Input, Measurement, and
rollup protobuf reads plus source-verified Measurement quarter edges with
legacy-compatible endpoint filtering. The Java 17
reporting runtime owns separately configurable HikariCP read/write pools and
injects them through the JDK `DataSource` bridge. Runtime Kafka/Flink, gRPC,
and an application host have not started. Architecture is under
`docs/architecture`, decisions under `docs/decisions`, the source protobuf is
under `proto`, and ClickHouse schemas are under `clickhouse/ddl`.

## Key rules

- `client_id` is globally unique and is the mandatory top-level scope.
- `tenant_id` is optional only.
- Location and physical location are different concepts and must never be unified.
- RDS/master-data DB is metadata source of truth only.
- The legacy raw reading store is a one-time migration source only.
- Object storage is the permanent canonical reading history.
- Kafka is transport and coordination, not 3-year historical storage.
- Flink performs live and historical aggregation.
- ClickHouse stores precomputed aggregates for reporting.
- Input 15-minute aggregation happens before Measurement aggregation.
- Measurement aggregation uses Input 15-minute aggregates, never raw readings.
- Historical reprocessing uses latest metadata.
- Metadata changes trigger full-range reprocessing.
- 15-minute aggregate changes automatically refresh hourly, daily, monthly, and yearly aggregates.
- Quality is stored as a scale-10 percentage
  `0.0000000000–100.0000000000` and must match legacy-visible semantics.

## Documentation index

Start here:

1. [`docs/architecture/01-problem-context-and-goals.md`](docs/architecture/01-problem-context-and-goals.md)
2. [`docs/architecture/02-domain-model.md`](docs/architecture/02-domain-model.md)
3. [`docs/architecture/03-target-architecture.md`](docs/architecture/03-target-architecture.md)
4. [`docs/architecture/08-input-aggregation-semantics.md`](docs/architecture/08-input-aggregation-semantics.md)
5. [`docs/architecture/09-measurement-aggregation-semantics.md`](docs/architecture/09-measurement-aggregation-semantics.md)
6. [`docs/architecture/10-quality-calculation.md`](docs/architecture/10-quality-calculation.md)
7. [`docs/architecture/12-historical-reprocessing.md`](docs/architecture/12-historical-reprocessing.md)
8. [`docs/architecture/13-reporting-api.md`](docs/architecture/13-reporting-api.md)
9. [`docs/architecture/18-implementation-roadmap.md`](docs/architecture/18-implementation-roadmap.md)

## Recommended implementation stack

- Flink jobs: Java 17 + Apache Flink Java DataStream API.
- Services: latest stable Java/Spring Boot stack compatible with selected dependencies.
- Shared aggregation library: Java 17 target compatibility so Flink jobs can reuse it.
- Internal service APIs: gRPC with unary and server-streaming methods.
- Browser-facing application API: REST/HTTP or BFF owned by the consuming application.
- Event contracts: Protobuf.
- Aggregates/reporting store: ClickHouse.
- Canonical historical store: object storage + Parquet, preferably Iceberg later.
- Local E2E: Docker Compose with Kafka, Flink, ClickHouse, MinIO, and PostgreSQL master-data simulator.

## First implementation milestone

Build pure Java calculation libraries and tests before distributed infrastructure:

- quarter timestamp generation with inclusive `from` and `to`
- incremental Input interpolation
- non-incremental Input bounded next-value selection
- Measurement sign/factor formula
- incremental Measurement consumption `T+15m - T`
- four Measurement quality fields
- higher-granularity rollup semantics
- timezone-aware Measurement presentation
