# ADR-0006: Historical Aggregation Uses Latest Metadata

## Status
Accepted

## Decision

Historical reaggregation always uses latest metadata at job start.

Do not use metadata valid during the historical time range.

Do not store metadata version on aggregate rows.

## Rationale

Business requirement is to recalculate history using current business rules.

## Consequences

- Metadata changes trigger full-range reprocessing.
- Historical jobs load metadata snapshot at job start.
