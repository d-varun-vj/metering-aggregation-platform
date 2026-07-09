# ADR-0007: 15-Minute Updates Automatically Refresh Rollups

## Status
Accepted

## Decision

Any 15-minute aggregate update automatically refreshes hourly, daily, monthly, and yearly aggregates.

## Rationale

Reports must always read synced precomputed aggregates with no extra manual refresh request.

## Consequences

- Add rollup orchestrator with dirty-bucket coalescing.
- Backfill, live, late, correction, and reprocess paths all trigger rollups.
