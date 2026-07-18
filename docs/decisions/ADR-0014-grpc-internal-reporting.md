# ADR-0014: gRPC for Internal Reporting Service Calls

## Status

Accepted

## Context

The Aggregator Reporting Service will be consumed by another application. Browser-facing APIs can remain REST/HTTP, but the internal application-to-aggregator call can use a more structured service contract.

## Decision

Use gRPC internally between the application and Aggregator Reporting Service.

Expose:

- unary RPC methods for normal queries
- server-streaming RPC methods for large time-series responses
- async export job methods for downloadable report files

## Consequences

- Strong service contracts via Protobuf.
- Streaming is available for large result sets.
- Report exports should still use async jobs and object storage for large files.
- Flink jobs remain aggregation workers only and do not expose reporting APIs.
