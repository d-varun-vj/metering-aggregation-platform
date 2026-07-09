# ADR-0003: Object Storage is Canonical Historical Reading Store

## Status
Accepted

## Decision

Use object storage as permanent canonical reading history. Kafka is not the 3-year storage layer.

## Rationale

Historical reaggregation must be possible at any time without reading legacy raw storage. Object storage is cheaper and better suited for 3-year canonical history.

## Consequences

- Store `canonical_input_reading_current` and up to two versions initially.
- Historical Input reprocessing reads object storage.
- Kafka handles transport, not long-term storage.
