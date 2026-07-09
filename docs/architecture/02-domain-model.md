# Domain Model

## Mandatory top-level scope

`client_id` is globally unique and mandatory.

`tenant_id` is optional only. It must not be required in event keys, aggregate keys, or Flink partitioning.

## Hierarchies

Reporting hierarchy:

```text
client_id
  -> location_id
    -> group_id
      -> measurement_id
```

Physical/device hierarchy:

```text
client_id
  -> physical_location_id
    -> physical_group_id
      -> device_id
        -> subdevice_id
          -> input_id
```

`location_id` and `physical_location_id` are separate concepts and must never be unified.

## Aggregate keys

Input aggregate key:

```text
client_id + input_id + read_time
```

Measurement aggregate key:

```text
client_id + measurement_id + read_time
```

Measurement aggregate records should also carry:

```text
location_id
group_id
```

for reporting filters.

## Core entities

### Input

Important fields:

- client_id
- physical_location_id
- physical_group_id
- device_id
- subdevice_id
- input_id
- metering_point_type_id
- medium / utility type
- unit
- incremental flag
- expected interval
- initial value
- multiplicand
- start_date
- end_date
- active/deleted flags

### Measurement

Important fields:

- client_id
- location_id
- group_id
- measurement_id
- measurement_type
- time_zone
- start_date
- end_date
- active/deleted flags

### Measurement dependency

Important fields:

- client_id
- measurement_id
- input_id
- sign
- factor
- required flag
- optional weight

Automatic Measurements use the same dependency model with exactly one Input.
