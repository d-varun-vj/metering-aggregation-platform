# ADR-0015: Precompute Hourly Aggregates

## Status

Accepted

## Context

The current system derives hourly reports from 15-minute rows at API time. The new platform may receive one-year hourly requests and high report concurrency.

## Decision

Physically precompute hourly aggregates in ClickHouse.

## Consequences

- One-year hourly reports scan fewer rows.
- Storage increases moderately.
- Hourly must be refreshed automatically whenever related 15-minute aggregates change.
