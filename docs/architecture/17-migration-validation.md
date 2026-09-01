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
- all rollup response denominators = elapsed timezone-aware 15-minute points
- Warsaw spring/autumn daily denominators = 92/100
- day/month/year integral materialized quality-sum conversion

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

## Executable contract baseline

Before production adapters, the Java reporting protobuf and ClickHouse schema
are validated independently of the calculation core:

- generated Java 17 messages preserve decimal text and optional presence;
- all six DDL files execute on pinned ClickHouse `26.4.4.38`;
- wide decimals and scale-10 quality survive insert/read round trips;
- null consumption and statistics remain null rather than zero;
- UTC/local boundary fields retain repeated Warsaw-hour identity.

The next adapter milestone must reuse these contracts and must not weaken these
assertions.

## Stateless boundary baseline

The first JDBC boundary is validated against the same pinned server for:

- all six domain-to-table write mappings;
- highest-version current-row reads before completeness filtering;
- client and identifier isolation;
- inclusive endpoints and deterministic order;
- value-versus-consumption completeness predicates;
- combined-data null-consumption behavior;
- exact fixed-scale protobuf decimals and optional presence; and
- repeated Europe/Warsaw local-hour identity through distinct UTC instants.

Aggregate-series summary quality remains outside this baseline until the
existing partial-range evidence gap is resolved. Quarter-edge protobuf and
adapter behavior are source-verified; API/database exports are still needed to
claim universal endpoint equivalence.
