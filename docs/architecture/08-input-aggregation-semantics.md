# Input Aggregation Semantics

## Goal

Preserve current Input 15-minute aggregation behaviour.

Input 15-minute aggregation is the first calculation layer.

Measurement aggregation must use Input 15-minute aggregates, not raw readings.

## Time range

Historical and API ranges include both `from` and `to`.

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
4. mark value as interpolated if the gap between previous and next reading exceeds threshold

Input interval may be used for gap/interpolation behaviour but must not be used as the quality denominator.

Boundary readings before and after the requested range are required.

## Non-incremental Inputs

For each 15-minute timestamp:

1. find first raw/canonical reading at or after the timestamp
2. accept it only if it is within 15 minutes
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
command_id/job_id
created_at
updated_at
```

No Input consumption field is required.

Input-level numeric quality is not part of current semantics. Existing row means complete for that point; missing row means missing.
