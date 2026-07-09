# ADR-0009: Initial Live Aggregation Grace Period is Zero

## Status
Accepted

## Decision

Initial grace period is `0 minutes`.

## Rationale

The first version must align with current aggregation behaviour and make 10:00–10:15 data available when the 10:15 boundary is reached.

## Consequences

- Late data updates already-calculated aggregates.
- Grace period remains configurable for future use.
