# ADR-0002: Keep Location and Physical Location Separate

## Status
Accepted

## Decision

`location_id` and `physical_location_id` are separate concepts and must never be unified.

## Rationale

Measurement reporting hierarchy and physical device hierarchy are different business concepts.

## Consequences

- Measurement aggregates store `location_id` and `group_id`.
- Input aggregates store `physical_location_id` and `physical_group_id`.
