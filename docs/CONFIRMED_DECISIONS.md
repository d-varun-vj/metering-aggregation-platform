# Confirmed Decisions

- `client_id` is globally unique and mandatory.
- `tenant_id` is optional.
- Reporting hierarchy is `client_id -> location_id -> group_id -> measurement_id`.
- Physical hierarchy is `client_id -> physical_location_id -> physical_group_id -> device_id -> subdevice_id -> input_id`.
- Location and physical location must never be unified.
- Processing stores UTC timestamps; Measurement responses present timestamps in Measurement timezone.
- Daily/monthly/yearly buckets use latest Measurement timezone.
- Measurement timezone changes trigger full reaggregation and all rollup refreshes.
- Historical ranges include both `from` and `to`.
- Command endpoints are rounded with the legacy minute-only quarter rule:
  seconds and nanoseconds are cleared, but an already quarter-aligned minute is
  not advanced.
- Incremental Input interpolation behaviour is preserved, including scale-10
  `HALF_UP` arithmetic and the shared single-reading exception.
- An incremental quarter exactly equal to either boundary reading is not
  classified as interpolated. Otherwise the gap is degraded only when it is
  strictly greater than `floor(input_interval_seconds * 1.5)`.
- Equivalent duplicate canonical readings at one Input timestamp collapse to
  one value. Conflicting values at the same canonical key are rejected before
  aggregation because the legacy database did not define deterministic order.
- Non-incremental Input bounded next-value behaviour is preserved.
- Missing Input 15-minute points are absent rows, as currently.
- Include Input initial value in aggregate value if possible.
- Automatic Measurement uses same dependency model with one Input.
- Measurement formula is `SUM(input_value * factor * sign)`.
- Incremental Measurement consumption is `value_at_T+15m - value_at_T`.
- For incomplete data, preserve the legacy per-Input implementation: only an Input active with values at both T and T+15m contributes its signed/factored delta. Do not subtract partial totals containing different Input sets.
- Non-incremental Measurement consumption equals value.
- Measurement aggregation waits for required Input 15-minute aggregates.
- A Measurement row is retained when Inputs are active but every contribution
  is missing; value and consumption are nullable and all four quality fields
  describe the missingness.
- Quality is percentage `0.0000000000–100.0000000000`, calculated from the
  legacy ratio at scale 10 with `RoundingMode.HALF_UP`.
- Quality is based on 15-minute points, not raw Input interval.
- Preserve four Measurement quality fields.
- `quality_percent` is convenience only, defaulting to min of four quality fields.
- Rollup quality uses the legacy aggregate-response denominator for both
  incremental and non-incremental Measurements: elapsed 15-minute points in
  the timezone-aware bucket. A Warsaw spring day therefore uses 92 and an
  autumn day 100.
- The legacy day/month/year materialized-view entity maps quality sums through
  an integral Java field. Preserve that client-visible conversion during
  compatibility; retain the exact percentage sums separately for validation.
- Metering values use decimal arithmetic only. ClickHouse draft value columns
  use `Decimal(76, 20)` and reporting protobufs carry decimal strings; adapters
  must reject values outside that contract rather than round silently.
- Current-table reporting selects the highest `calculation_version` per
  logical key before applying completeness filters; it does not depend on
  asynchronous ReplacingMergeTree merges or unconditional `FINAL` queries.
- `calculation_run_id` and `calculation_version` are mandatory aggregate-write
  provenance. `command_id` is optional and is populated only when an
  originating historical/manual request exists; live aggregation must not
  fabricate one.
- Aggregate write batches are fully validated before a connection opens. Each
  operation uses one connection and one prepared statement per populated
  target table; retry safety comes from logical keys and calculation versions,
  not cross-table transaction atomicity.
- Reading endpoints filter on value incomplete quality. Consumption endpoints
  filter on consumption incomplete quality. Combined endpoints filter on
  value completeness and preserve the legacy zero-consumption-quality nulling
  rule.
- Aggregate-series summary quality remains unset until partial-range and wholly
  absent-bucket legacy behavior is independently verified. The four point-level
  quality fields remain authoritative.
- Hourly is precomputed.
- Any 15-minute update refreshes all higher granularities.
- Metadata changes trigger whole-range reaggregation.
- Input start/end changes remove/supersede data outside new valid range.
- Measurement-only reprocess reads ClickHouse Input 15m aggregates.
- Input-affecting reprocess reads latest canonical readings from object storage.
- Live aggregation continues during historical reprocessing.
- Reports serve latest available data with reprocessing status by default.
- Download/export reports may wait for reprocessing if requested.
- Canonical readings retained for 3 years initially.
- Keep current + max two versions initially for audit/correction trace.
- All aggregate granularities retained in ClickHouse for 3 years.
- Historical processing concurrency starts at 10 Input jobs and 10 Measurement jobs.
- If historical Input reprocessing is ongoing, overlapping dependent historical Measurement jobs wait.
- Live Input aggregation does not block Measurement historical aggregation.
- Flink jobs use Java 17.
- Other services can use latest stable Java/Spring Boot, while shared libraries target Java 17.
