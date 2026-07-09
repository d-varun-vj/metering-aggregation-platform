# ADR-0008: Use gRPC for Internal Reporting API

## Status
Accepted

## Decision

Use gRPC between the consuming application and Aggregator Reporting Service. Provide both unary and server-streaming methods.

## Rationale

The browser-facing app can expose REST/HTTP, while internal service-to-service calls benefit from typed contracts and streaming for large result sets.

## Consequences

- Define reporting proto contracts.
- Keep async export path for downloadable reports.
- Do not expose reporting directly from Flink jobs.
