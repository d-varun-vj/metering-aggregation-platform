# ADR-0018: Validate Storage and Reporting Contracts Executably Before Adapters

## Status

Accepted

## Context

The reporting protobuf and six ClickHouse aggregate DDLs were initially
validated as text and against Java domain record shapes. Text inspection
cannot prove generated Java compatibility, protobuf presence behavior, or the
behavior of wide decimals and timezone fields in a real ClickHouse server.

Starting production adapters before those contracts execute would move schema
and serialization uncertainty into the reporting boundary.

## Decision

- Generate reporting messages and descriptors in a Java 17 contract-only
  module using protobuf Java `4.35.0` and protoc `4.35.0`.
- Keep gRPC and application-framework stubs out of this milestone. A later
  reporting service may add transport generation around the same contract.
- Execute all six checked-in DDL files in tests against the pinned image
  `clickhouse/clickhouse-server:26.4.4.38`.
- Use Testcontainers `2.0.5` and ClickHouse JDBC `0.9.1` only in the test-only
  storage-contract module.
- Prove exact decimal value, decimal scale, null presence, UTC/local boundary,
  and repeated Warsaw DST-hour behavior before implementing a production
  ClickHouse storage/reporting adapter.
- Keep Kafka and Flink outside this milestone.

## Consequences

- The generated protobuf artifact can be reused by a later reporting boundary
  while remaining Java 17 compatible.
- The ordinary repository test lifecycle requires a working Docker daemon for
  the executable storage-contract test.
- ClickHouse `toString(Decimal)` may omit insignificant trailing zeroes.
  Storage assertions therefore compare `BigDecimal` numerically, assert the
  JDBC scale, and verify the physical `system.columns` type. Protobuf string
  assertions remain lexically exact.
- No production database client or reporting service is introduced by this
  decision.
