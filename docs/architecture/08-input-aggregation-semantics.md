# Input Aggregation Semantics

## Goal

Preserve current Input 15-minute aggregation behaviour.

Input 15-minute aggregation is the first calculation layer.

Measurement aggregation must use Input 15-minute aggregates, not raw readings.

## Time range

Historical and API ranges include both `from` and `to`.

The legacy command rounding rule looks only at the minute. Both endpoints have
seconds and nanoseconds cleared. A timestamp whose minute is already 0, 15,
30, or 45 remains in that quarter even when its seconds are non-zero; otherwise
the upper endpoint advances to the next quarter.

Example:

```text
2025-05-01T00:00:00Z to 2025-07-01T00:00:00Z
```

includes the `2025-07-01T00:00:00Z` timestamp.

## Incremental Inputs

For each 15-minute timestamp:

1. find previous raw/canonical reading
2. find next raw/canonical reading
3. linearly interpolate value at the 15-minute timestamp
4. if the quarter equals either reading timestamp, mark it non-interpolated
5. otherwise mark it interpolated only when the gap between readings is
   strictly greater than `floor(input_interval_seconds * 1.5)`

For compatibility, an exact non-first reading still uses the preceding
raw-reading segment's two-step interpolation arithmetic: round the delta to
scale 10 `HALF_UP`, add the preceding raw value, then round the result to scale
10 `HALF_UP`. Its `interpolated` flag remains `false`; the flag identifies a
gap-filled quarter rather than whether interpolation arithmetic was used.

Input interval may be used for gap/interpolation behaviour but must not be used as the quality denominator.

Boundary readings before and after the requested range are required.

Legacy has one shared exception before the incremental/non-incremental split:
when exactly one source reading is available, every requested quarter at or
before that reading and less than 15 whole minutes away (900 seconds)
receives that value with `interpolated = false`.

The canonical current-reading key must be unique. Equal duplicate values at
the same `client_id + input_id + read_time_utc` are idempotently collapsed.
Conflicting duplicate values are rejected because the legacy query ordered
only by `read_time`, so no deterministic compatible winner exists.

## Non-incremental Inputs

For each 15-minute timestamp:

1. find first raw/canonical reading at or after the timestamp
2. accept it only if it is strictly less than 15 whole minutes after the quarter
3. write the value with `interpolated = false`
4. if no suitable value exists, no row is written

No linear interpolation is used.

## Missing points

Missing Input 15-minute points behave as current system:

```text
no row = missing point
```

Measurement aggregation must reconstruct expected 15-minute points and treat absent Input rows as missing contributions.

## Initial value

Target design should include `initial_value` in aggregate value if possible.

Recommended validation-friendly storage during early phases:

```text
base_value_without_initial
initial_value
value = base_value_without_initial + initial_value
```

After validation, storage may be simplified.

## Input aggregate fields

```text
client_id
physical_location_id
physical_group_id
device_id
subdevice_id
input_id
read_time_utc
value
interpolated
calculation_run_id
calculation_version
command_id/job_id (optional originating request provenance)
created_at
updated_at
```

No Input consumption field is required.

Input-level numeric quality is not part of current semantics. Existing row means complete for that point; missing row means missing.
