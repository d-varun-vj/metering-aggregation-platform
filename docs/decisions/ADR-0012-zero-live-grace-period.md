# ADR-0012: Zero Live Aggregation Grace Period Initially

## Status

Accepted

## Context

The current aggregation behaviour does not wait for an additional grace period before calculating the next 15-minute aggregate. Live data must be available within 15 minutes.

## Decision

Set initial live aggregation grace period to zero.

```yaml
aggregation:
  live:
    grace-period: PT0M
```

Late data is handled by recalculating affected Input and Measurement aggregates and refreshing all rollups.

## Consequences

- Live aggregates are available quickly.
- Late arrivals may cause more aggregate updates.
- The grace period remains configurable for future provider-specific tuning.
