# Quality Calculation

## Storage format

Quality is stored as percentage:

```text
0.0000000000 to 100.0000000000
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

The legacy aggregate-response calculator does not branch on Measurement
behaviour. For both incremental and non-incremental Measurements it uses:

```text
denominator = elapsed whole minutes between timezone-aware bucket boundaries / 15
```

Consequently a normal hour/day uses 4/96 points, a Europe/Warsaw spring day
uses 92, and an autumn day uses 100. Monthly and yearly denominators likewise
follow actual UTC elapsed duration between local-calendar boundaries.

Each rollup quality field is calculated from the sum of its corresponding
15-minute percentage field divided by that denominator. Rollup
division uses legacy calculation scale 10 with `RoundingMode.HALF_UP`. Results
remain bounded to `0.0000000000–100.0000000000`.

The legacy day/month/year continuous-aggregate entity declares each SQL
`SUM(numeric_quality)` as Java `long`. Therefore the client-visible path first
truncates each materialized ratio sum toward zero before division. The new
calculation core preserves this response quirk for day/month/year percentages
while retaining exact percentage sums in their authoritative sum fields.
Hourly aggregation is constructed from quarter rows and does not perform this
integral materialized-view conversion.

The ClickHouse 15-minute and rollup DDL uses `Decimal(13, 10)` for each detailed quality
percentage and the convenience percentage so values such as
`100.0000000000` are persisted without loss. The quality-sum columns remain
`Decimal(18, 10)`, which retains scale-10 source-quality sums across the
supported rollup horizon.

## Flags

For API flags:

```text
quality_percent == 100.00 -> not incomplete/not interpolated
quality_percent < 100.00  -> incomplete/interpolated/degraded flag true
```
