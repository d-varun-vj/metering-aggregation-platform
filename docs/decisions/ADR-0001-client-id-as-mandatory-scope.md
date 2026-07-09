# ADR-0001: Use client_id as Mandatory Scope

## Status
Accepted

## Decision

Use `client_id` as the mandatory globally unique top-level scope for events, aggregates, metadata, and reporting.

`tenant_id` is optional only.

## Rationale

The business hierarchy and current master data require client-first aggregation. Tenant concepts may exist for authorization but should not be required by aggregation logic.

## Consequences

- Kafka keys use `client_id`.
- ClickHouse ORDER BY keys start with `client_id`.
- Metadata topics are keyed by `client_id + entity_id`.
