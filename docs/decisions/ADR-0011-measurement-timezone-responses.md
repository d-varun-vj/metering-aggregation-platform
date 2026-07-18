# ADR-0011: Measurement Reporting Responses Use Measurement Timezone

## Status

Accepted

## Context

Aggregator consumers expect Measurement data to be presented in the Measurement's configured timezone. Internally, UTC timestamps are useful for processing and storage, but API consumers should receive Measurement-local timestamps.

## Decision

Store both UTC and local Measurement timestamps for Measurement aggregates:

- `read_time_utc`
- `read_time_local`
- `time_zone`

The primary reporting timestamp returned for Measurement data is the Measurement-local timestamp.

## Consequences

- Daily/monthly/yearly buckets must be generated using the latest Measurement timezone.
- Timezone metadata changes trigger full reaggregation and refresh of all granularities.
- UTC may still be exposed for diagnostics.
