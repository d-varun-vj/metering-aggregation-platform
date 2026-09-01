# Measurement Aggregation Semantics

## Principle

Measurement aggregation starts only after corresponding Input 15-minute aggregates are complete or missingness is known.

Measurement aggregation uses Input 15-minute aggregates, never raw canonical readings directly.

## Formula

```text
measurement_value = SUM(input_15m_value * factor * sign)

PLUS  = +1
MINUS = -1
```

Automatic Measurements use the same dependency model with one Input.

## Non-incremental Measurements

```text
value = SUM(current Input values)
consumption = value
```

Consumption quality equals value quality.

## Incremental Measurements

```text
value_at_T = SUM(Input values at T)
consumption_at_T = value_at_T+15m - value_at_T
```

Incremental Measurement aggregation must read one extra 15-minute point after requested `to`.

For complete data with the same active dependencies at both timestamps, this is equivalent to summing each signed/factored Input delta. For compatibility with `rhino-energy/aggregator`, incomplete data must use the per-Input calculation:

```text
consumption_at_T = SUM((input_value_at_T+15m - input_value_at_T) * factor * sign)
```

An Input contributes only when it is active and has a value at both T and T+15m. Do not subtract partial Measurement values assembled from different Input sets.

## Missing Inputs

Absent Input rows are reconstructed as missing 15-minute points.

A Measurement should still be produced when possible with degraded quality according to existing semantics.

If one or more Inputs are active but every value contribution is missing, the
legacy calculator still produces the quarter row. Its `value` is `null`; a
non-incremental `consumption` is also `null`, and an incremental consumption is
`null` unless at least one active Input has a complete current/next pair. The
four detailed quality fields remain populated. No row is emitted only when no
dependency is active for that quarter.

## Timestamps and timezone

Storage and processing use UTC timestamps for ordering and partitioning.

Reporting responses must present Measurement timestamps in the Measurement timezone.

Measurement aggregate tables should carry both:

```text
read_time_utc
read_time_local
time_zone
```

Daily/monthly/yearly bucket boundaries use latest Measurement timezone.

If Measurement timezone changes, full reaggregation and all granularity refreshes are required.

## Measurement aggregate fields

```text
client_id
location_id
group_id
measurement_id
read_time_utc
read_time_local
time_zone
value
consumption
value_interpolated_quality_percent
value_incomplete_quality_percent
consumption_interpolated_quality_percent
consumption_incomplete_quality_percent
quality_percent
calculation_run_id
calculation_version
command_id/job_id (optional originating request provenance)
created_at
updated_at
```

`value` and `consumption` are nullable to preserve missing-quarter behaviour.
