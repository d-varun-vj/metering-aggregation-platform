# ADR-0010: Store Quality as Percentage with Four Detailed Fields

## Status
Accepted

## Decision

Store quality as 0–100 percentage and preserve four Measurement quality fields.

## Rationale

Existing business semantics distinguish value/consumption and incomplete/interpolated quality.

## Consequences

- `quality_percent` is convenience only.
- Authoritative fields are value/consumption incomplete/interpolated quality percentages.
