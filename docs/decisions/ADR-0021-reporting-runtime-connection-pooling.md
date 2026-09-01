# ADR-0021: Own ClickHouse Pools in the Reporting Runtime

## Status

Accepted

## Context

`adapters:clickhouse-reporting` deliberately owns no pool, configuration,
service lifecycle, or operational metrics. It accepts a `SqlConnectionProvider`
and closes each borrowed JDBC connection after an operation. That is the correct
library boundary, but it is not sufficient for a networked reporting service.

The runtime needs bounded, externally configured connection acquisition,
health checks, graceful shutdown, and observable independent capacity for
reads and writes. Historical aggregate writes must not exhaust synchronous
reporting connections.

## Decision

- Add `services:reporting-runtime` as a Java 17 runtime foundation outside the
  pure calculation libraries and the stateless ClickHouse adapter.
- Pin HikariCP `7.1.0` as the concrete JDBC pool. The pool uses JDBC standard
  validation by default; an externally configured validation query is available
  for a driver that requires it.
- Create distinct read and write pools. The write connection details may fall
  back to the read endpoint, but capacity and pool names remain independent.
- Configure the runtime from `REPORTING_CLICKHOUSE_READ_*` and
  `REPORTING_CLICKHOUSE_WRITE_*` environment variables. JDBC URL configuration
  carries ClickHouse TLS options; credentials remain runtime-only inputs.
- Expose pool size, minimum idle connections, connection and validation
  timeouts, idle timeout, maximum lifetime, pool name, and optional validation
  query through those variables.
- Inject the read pool into `ClickHouseReportingBoundary` and the write pool
  into `ClickHouseAggregateWriter` through `DataSourceConnectionProvider`.
- Make the runtime `AutoCloseable`; it owns and closes both pools. The adapter
  continues to return borrowed connections to their pool by calling
  `Connection.close()`.
- Expose pool utilization snapshots and a `SELECT 1` health check. Application
  hosting and OpenTelemetry export remain the transport milestone's concern.

## Consequences

- The stateless adapter remains free of a concrete pool dependency and has no
  lifecycle coupling.
- A host can fail readiness on a failed runtime health check and publish the
  returned pool metrics through its observability system.
- The initial environment defaults are intentionally conservative development
  defaults. Production sizes require the planned throughput/load evidence and
  are not prescribed by this ADR.
- Connection reuse, exhaustion, and runtime shutdown have in-memory integration
  coverage. A pinned ClickHouse integration test proves read/write pool health.
  Production ClickHouse recovery and production sizing still need ClickHouse-
  backed load tests before a network service is released.
