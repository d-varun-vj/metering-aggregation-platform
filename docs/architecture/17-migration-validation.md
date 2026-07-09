# Migration and Validation Plan

## Principle

Data must match between the old and new aggregation systems first.

Improvements can be added later behind feature flags.

## Validation scope

Validate a small set first:

- few Inputs
- few Measurements
- automatic Measurement
- virtual Measurement with many Inputs
- incremental Measurement
- non-incremental Measurement
- daily/monthly/yearly sample reports

## Input validation

Validate:

- Input 15-minute value
- Input interpolated flag
- incremental Input interpolation
- non-incremental bounded next-value behaviour
- boundary value before range
- boundary value after range
- inclusive `from`/`to`
- Input start/end handling
- initial value application
- missing Input point behaviour as absent row

For early validation, store:

```text
base_value_without_initial
initial_value
value
```

so old API outputs and raw stored values can both be compared.

## Measurement validation

Validate:

- Measurement 15-minute value
- Measurement 15-minute consumption
- automatic Measurement with one Input
- virtual Measurement with multiple Inputs
- PLUS sign
- MINUS sign
- factor
- Input start/end exclusion inside Measurement calculation
- incremental Measurement `T+15m - T`
- non-incremental `consumption = value`
- null/missing Input contribution behaviour

## Quality validation

Validate:

- value_interpolated_quality_percent
- value_incomplete_quality_percent
- consumption_interpolated_quality_percent
- consumption_incomplete_quality_percent
- quality_percent = min(all four)
- incremental rollup denominator = expected 15-minute points
- non-incremental rollup denominator = values_count

## Rollup validation

Validate:

- hourly
- daily
- monthly
- yearly
- timezone bucket boundaries
- DST 23/25 hour days
- value = first value by read_time
- consumption = sum consumption
- min_consumption_by_read_time
- min_consumption
- max_consumption
- avg_consumption
- values_count
- quality sums
- quality percentages

## API validation

Validate business endpoint distinctions:

- Input values
- Measurement readings
- Measurement consumptions
- combined Measurement data
- quarter edges
- aggregate responses
- incomplete filtering
- interpolated/incomplete flags
- gap filling behaviour
- Measurement timezone timestamp presentation
