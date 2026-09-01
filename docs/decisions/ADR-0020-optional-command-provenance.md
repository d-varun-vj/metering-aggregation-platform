# ADR-0020: Keep Originating Command Provenance Optional

## Status

Accepted

## Context

Input and Measurement 15-minute aggregate rows record a mandatory
`calculation_run_id` and `calculation_version`. The initial ClickHouse DDL also
made `command_id` mandatory, and the JDBC writer consequently rejected an
aggregate without one.

That requirement does not fit every production path. A historical or manual
reprocessing request has an originating command/request identifier, but live
aggregation and metadata-triggered recalculation can start from events without
an aggregation command. The aggregate-update event contracts carry
`calculation_run_id` and `calculation_version`, not `command_id`. Fabricating a
command identifier for those paths would give the audit field a false meaning.

The originating command does not participate in aggregate identity,
calculation, replacement ordering, idempotency, or reporting.

## Decision

- Keep `calculation_run_id` and `calculation_version` mandatory for every
  aggregate write.
- Treat `command_id` as optional provenance identifying the historical/manual
  request that originated the calculation, when such a request exists.
- Store an absent command as SQL `NULL`; do not synthesize an empty string or a
  command identifier for live aggregation.
- Preserve a supplied command identifier unchanged for audit correlation.
- Keep the existing column name in this bounded compatibility change. A future
  contract version may rename it to `source_request_id` if that improves the
  wider orchestration vocabulary.

## Consequences

- Live Input and Measurement quarter writes require no artificial command.
- Historical writes can still be correlated to their originating request.
- Current-row selection continues to use the logical aggregate key,
  `calculation_version`, and `updated_at`; it is unaffected by command
  provenance.
- Rollup tables remain unchanged because they already record calculation run
  and version without a command field.
- This decision does not define deletion/tombstone behavior and does not alter
  aggregation calculations or reporting results.
