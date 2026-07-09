# Metadata Projector

## Purpose

The Metadata Projector converts master data into stream-friendly projections.

Flink and ingress services must not query the master-data database per event.

## Flow

```text
master-data database
  -> Metadata Projector
  -> Kafka compacted metadata topics
  -> ingress cache / Flink state
```

## Metadata topics

- md.input.v1
- md.measurement.v1
- md.measurement-dependency.v1
- md.input-to-measurement-index.v1
- md.connector-input-mapping.v1
- md.metering-point-type.v1
- md.quality-policy.v1
- md.metadata-change.v1

Use compacted topics for latest-state metadata.

## InputProjection

Key:

```text
client_id + input_id
```

Fields:

```text
client_id
physical_location_id
physical_group_id
device_id
subdevice_id
input_id
metering_point_type_id
medium
unit
incremental
expected_interval_seconds
initial_value
multiplicand
start_date
end_date
active
deleted
updated_at
```

## MeasurementProjection

Key:

```text
client_id + measurement_id
```

Fields:

```text
client_id
location_id
group_id
measurement_id
measurement_type
time_zone
start_date
end_date
active
deleted
updated_at
```

## MeasurementDependencyProjection

Key:

```text
client_id + measurement_id
```

Fields:

```text
client_id
measurement_id
formula_type
inputs[]:
  input_id
  sign
  factor
  required
  weight optional
```

## InputToMeasurementIndex

Key:

```text
client_id + input_id
```

Fields:

```text
client_id
input_id
measurements[]:
  measurement_id
  location_id
  group_id
```

This index allows late Input updates and Input reprocessing to discover dependent Measurements quickly.

## Metadata changes

Any aggregation-impacting metadata change must:

1. publish latest metadata projection
2. update Flink/ingress caches
3. trigger full-range reprocessing

Historical aggregation always uses latest metadata.

No metadata version is stored on aggregate rows.

## Aggregation-impacting examples

Input-affecting:

- start/end date
- initial value
- multiplicand
- interval
- unit
- incremental flag
- metering point type
- interpolation/quality policy

Measurement-affecting:

- start/end date
- type
- timezone
- sign/factor
- dependency add/remove
- formula
- quality weighting

## Non-impacting examples

- display name
- description
- display order
- comments
- UI-only flags
