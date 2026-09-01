# Next Steps

## Immediate bounded milestone

Expand aggregate-response compatibility evidence before adding a network
service:

1. obtain legacy API/database exports for partial aggregate ranges and wholly
   absent buckets;
2. resolve and test the two aggregate-series summary quality fields;
3. run ClickHouse-backed recovery, exhaustion, and load tests before setting
   production pool and batch defaults;
4. then add a thin stateless gRPC transport around the proven boundary;
5. keep production calculation behavior unchanged.

## Reporting runtime foundation

`services:reporting-runtime` now owns separate HikariCP `7.1.0` read/write
pools. Before exposing the reporting boundary as a network service:

1. configure JDBC TLS/credentials and the separately sized read/write pools in
   the deployment environment;
2. export runtime health and pool snapshots through application metrics;
3. prove ClickHouse-backed exhaustion behavior and recovery in integration
   tests; and
4. load-test pool and batch limits before setting production defaults.

The calculation libraries and stateless JDBC adapter must not own or depend on
a specific pool implementation. `Connection.close()` in adapter code remains
the return-to-pool boundary.

## Following milestones

1. Add reporting pagination/streaming and operational query limits.
2. Build the live Input Flink adapter around the unchanged pure core.
3. Build the dependent Measurement adapter and dirty-rollup refresh flow.
4. Add metadata projection and historical orchestration.

Kafka/Flink work must not begin by changing or duplicating the verified
calculation algorithms.
