# Quality Calculation

## Storage format

Quality is stored as percentage:

```text
0.00 to 100.00
```

Legacy ratio values `0.0–1.0` must be converted:

```text
quality_percent = quality_ratio * 100
```

## Authoritative fields

Store all four fields:

```text
value_interpolated_quality_percent
value_incomplete_quality_percent
consumption_interpolated_quality_percent
consumption_incomplete_quality_percent
```

These are authoritative.

`quality_percent` is a convenience field only.

Recommended convenience rule:

```text
quality_percent = min(
  value_interpolated_quality_percent,
  value_incomplete_quality_percent,
  consumption_interpolated_quality_percent,
  consumption_incomplete_quality_percent
)
```

Specific APIs must still use the relevant detailed field.

## Quality denominator

Quality is based on 15-minute data points.

It is not based on raw Input reporting interval.

## 15-minute non-incremental Measurement quality

For active Inputs at timestamp T:

```text
missing_count = active Inputs with no Input 15m value
interpolated_or_missing_count = active Inputs with interpolated value or missing value
```

```text
value_incomplete_quality_percent =
  100 * (active_input_count - missing_count) / active_input_count

value_interpolated_quality_percent =
  100 * (active_input_count - interpolated_or_missing_count) / active_input_count
```

If active_input_count is zero, quality is zero.

For non-incremental Measurements:

```text
consumption_incomplete_quality_percent = value_incomplete_quality_percent
consumption_interpolated_quality_percent = value_interpolated_quality_percent
```

## 15-minute incremental Measurement quality

For value quality, use current timestamp T.

For consumption quality, both T and T+15m are required.

Only Inputs active at both T and T+15m enter the legacy consumption denominator. An Input that is outside its valid range at either timestamp contributes neither consumption points nor a consumption delta.

```text
required_consumption_points = inputs_active_at_both_timestamps * 2
```

```text
consumption_incomplete_quality_percent =
  100 * (required_points - missing_points) / required_points

consumption_interpolated_quality_percent =
  100 * (required_points - interpolated_or_missing_points) / required_points
```

## Higher granularity denominator

Incremental Measurements:

```text
denominator = expected 15-minute points in bucket
```

Example daily:

```text
96 expected points
```

Non-incremental Measurements:

```text
denominator = values_count
```

This preserves current business-confirmed behaviour.

## Flags

For API flags:

```text
quality_percent == 100.00 -> not incomplete/not interpolated
quality_percent < 100.00  -> incomplete/interpolated/degraded flag true
```
