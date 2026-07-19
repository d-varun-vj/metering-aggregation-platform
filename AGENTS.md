# Metering Aggregation Platform — Codex Instructions

## Purpose

Build a production-ready utility metering aggregation platform while first preserving the behavior of the existing aggregator exactly. Compatibility comes before optimization. Architectural changes require an ADR under `docs/decisions/`.

The authoritative behavioral reference is the `rhino-energy/aggregator` project. Before changing aggregation, interpolation, quality, or rollup calculations, inspect the corresponding legacy implementation and tests. Documentation shorthand must not be used to introduce behavior that differs from that project.

Before editing code, read:

1. `README.md`
2. `docs/CONFIRMED_DECISIONS.md`
3. The relevant files under `docs/architecture/`
4. `docs/development/CURRENT_MILESTONE.md`

If documentation conflicts, stop and identify the conflict before editing.

## Build and development commands

- Use the checked-in Gradle Wrapper: `./gradlew`.
- Baseline verification: `./gradlew clean test`.
- Run the smallest affected module test first, then the full build.
- Use Java 17 for Flink jobs and all shared libraries used by Flink.
- Other services may use the latest stable Java/Spring Boot combination selected by the repository, but shared code must remain Java 17 bytecode-compatible.
- Do not disable tests, relax assertions, or suppress errors to make a build pass.
- Do not commit or push unless the user explicitly requests it.

## Domain identity and hierarchy

- `client_id` is globally unique and mandatory.
- `tenant_id` is optional and must not become a required aggregation key.
- Reporting hierarchy: `client_id -> location_id -> group_id -> measurement_id`.
- Physical hierarchy: `client_id -> physical_location_id -> physical_group_id -> device_id -> subdevice_id -> input_id`.
- `location_id` and `physical_location_id` are different concepts and must never be unified.
- Automatic Measurements use the same dependency model as Virtual Measurements, with exactly one Input.

## Time semantics

- Canonical event and storage keys use UTC instants.
- Measurement data returned to consuming applications must be presented in the latest Measurement timezone.
- Persist enough information to produce unambiguous local timestamps, including DST transitions.
- Daily, monthly, and yearly boundaries use the latest Measurement timezone.
- Requested aggregation ranges are inclusive at both `from` and `to` to preserve current behavior.
- Live aggregation grace period is `0` initially. Keep it configurable for a future change.

## Input aggregation compatibility

- Input 15-minute aggregation is calculated before Measurement aggregation.
- Incremental Inputs preserve the existing linear interpolation behavior using boundary readings before and after the range.
- The Input reporting interval may affect interpolation gap detection, but it is not a quality denominator.
- Non-incremental Inputs preserve the existing bounded next-value behavior: use the first reading at or after a quarter timestamp only when it is less than 15 minutes after that timestamp.
- Missing Input quarter data is represented as it is today: no stored 15-minute row.
- Non-incremental Input aggregation does not calculate a numeric quality value. Existing row means available and `interpolated=false`; absent row means missing.
- Include the Input initial value in the business value when possible. During compatibility validation, retain enough information to compare both the old stored quarter value and the old API-visible value.

## Measurement aggregation compatibility

- Measurement aggregation must use completed Input 15-minute aggregates, never raw readings.
- Formula: `SUM(input_value * factor * sign)`, where sign is `+1` or `-1`.
- Non-incremental Measurement: `consumption = value`.
- Incremental Measurement: `consumption(T) = value(T+15m) - value(T)`.
- Preserve the legacy `rhino-energy/aggregator` incomplete-data behavior: calculate incremental consumption per Input and add a delta only when that Input is active and has values at both T and T+15m. Never subtract partial Measurement totals built from different Input sets.
- Measurement aggregation waits for every required Input quarter to be resolved as present or missing.
- Late or corrected Input data recalculates the affected Input quarter, then every dependent Measurement quarter, then all affected rollups.

## Quality compatibility

Do not invent a new generic quality algorithm. Preserve the existing aggregator behavior.

Authoritative Measurement quality dimensions are:

1. value interpolated quality
2. value incomplete quality
3. consumption interpolated quality
4. consumption incomplete quality

Store exposed quality values as percentages from `0.00` to `100.00`.

For a 15-minute non-incremental Measurement:

- value incomplete quality is based on active Inputs missing a quarter value;
- value interpolated quality treats interpolated or missing Input quarters as degraded;
- consumption quality equals value quality.

For a 15-minute incremental Measurement:

- value quality uses the current quarter;
- consumption quality uses both the current and next quarter for each active Input.

Higher-granularity denominator:

- incremental Measurement: expected 15-minute reporting points using the existing range arithmetic; a daily bucket uses 96 as the denominator. Preserve this legacy rule across timezone/DST cases unless compatibility tests from the current aggregator prove a different result;
- non-incremental Measurement: actual `values_count`.

A generic `quality_percent` must not replace the four authoritative fields. If retained as a convenience field, its endpoint-specific meaning must be documented and must not change legacy filtering behavior.

## Rollups

- Every 15-minute insert, correction, deletion, or reprocessing result automatically refreshes hourly, daily, monthly, and yearly aggregates.
- No caller must request higher granularities separately.
- Precompute hourly aggregates because long hourly ranges, including one year, are valid reporting requests.
- Initially derive every higher granularity directly from 15-minute Measurement aggregates for compatibility.
- Coalesce dirty hourly/day/month/year keys before recalculation.

## Metadata and reprocessing

- The existing master-data database remains the source of truth for current metadata.
- A Metadata Projector publishes current projections; streaming jobs cache them in managed state and do not query RDS per event.
- Historical aggregation always uses the latest metadata available when the job starts.
- Do not use time-effective historical metadata for recalculation and do not require metadata version columns on aggregate rows.
- Every aggregation-impacting Input or Measurement metadata change triggers full-range reprocessing.
- An Input start/end change recalculates the new valid range and removes current aggregates outside it.
- Input-affecting reprocessing reads the latest effective reading from `canonical_input_reading_current` in object storage.
- Measurement-only reprocessing reads `input_aggregate_15m_current` from ClickHouse.
- Keep current canonical readings for three years and at most two reading versions initially for audit/correction trace.
- Keep all aggregate granularities queryable for three years. Older ClickHouse parts may be recompressed or moved to a colder volume, but reaggregation must remain possible.

## Historical job orchestration

- Input historical concurrency and Measurement historical concurrency are separate, each initially limited to 10 independent entities.
- An overlapping dependent Measurement historical job waits for an active Input historical job that affects one of its Inputs.
- Live Input aggregation does not block Measurement historical aggregation.
- Live processing continues while historical jobs run in isolated resources.
- Normal reports may serve the latest promoted aggregate with a reprocessing status. Strict exports may wait for relevant reprocessing partitions.

## Platform boundaries

- Kafka/MSK is the streaming backbone for live canonical readings, compacted metadata projections, aggregate update events, and replayable recent events.
- Object storage is the long-term canonical reading source.
- Flink performs stateful live aggregation and bounded historical calculation.
- ClickHouse stores precomputed aggregates used by reporting.
- SQS FIFO may be used for ordered background commands such as reprocessing, connector polling, and exports only after an ADR confirms the final command-queue choice.
- Flink jobs must not expose reporting APIs.
- A stateless Reporting Service reads ClickHouse.
- Internal application-to-reporting communication should support gRPC unary and server-streaming calls.
- Large downloadable reports should be asynchronous files in object storage; the browser-facing application may expose REST/BFF endpoints.

## Code boundaries

Pure business modules must not depend on Spring, Flink, Kafka, SQS, ClickHouse, JPA, Hibernate, Jackson, or Lombok unless an ADR explicitly changes this rule.

Keep framework adapters outside the calculation core. Use immutable Java types and `BigDecimal` for metering values and factors.

## Agent workflow

1. Inspect the repository and relevant documentation.
2. Run the existing tests before editing.
3. State the smallest safe implementation plan and exact files to change.
4. Make one bounded change.
5. Add focused tests for every business rule changed.
6. Run the affected module tests, then `./gradlew clean test`.
7. Review the diff for unrelated edits.
8. Update `docs/development/CURRENT_MILESTONE.md` and architecture/business-rule docs when behavior changes.
9. Never silently change compatibility semantics.
