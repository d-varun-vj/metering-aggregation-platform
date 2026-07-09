# ADR-0005: Use ClickHouse for Aggregate Serving

## Status
Accepted

## Decision

Use ClickHouse as the precomputed aggregate reporting store.

## Rationale

Reports read aggregates only and require fast scans over time-series and dimensional filters.

## Consequences

- Store 15m/hourly/daily/monthly/yearly aggregates for 3 years.
- Use compression/tiering for older data.
- Reporting service reads ClickHouse, not raw storage.
