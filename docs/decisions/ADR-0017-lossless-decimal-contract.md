# ADR-0017: Use Decimal Strings and Wide ClickHouse Decimals

## Status

Accepted

## Context

The calculation core uses `BigDecimal`. Legacy interpolation and quality use
scale 10, while signed dependency factors can retain more fractional digits.
The supplied legacy exports contain scale-10 aggregate values and qualities.
The earlier ClickHouse `Decimal(18, 6)` and protobuf `double` drafts could
silently change those results.

## Decision

- Use `Decimal(76, 20)` for Input, Measurement, consumption, and rollup
  metering-value columns.
- Use `Decimal(13, 10)` for 15-minute and rollup quality percentages.
- Use `Decimal(18, 10)` for rollup quality sums.
- Encode metering and quality decimals as plain strings in protobuf contracts.
- Use protobuf presence for nullable Measurement values, consumptions, and
  rollup statistics.
- Require future adapters to validate precision/scale and reject values that
  do not fit; adapters must not silently round.

## Consequences

- Java `BigDecimal` values avoid binary floating-point conversion at storage
  and reporting boundaries.
- The selected value contract covers the observed legacy exports and current
  scale-20 factor tests with substantial integer headroom.
- ClickHouse rows are wider than the earlier draft.
- Protobuf consumers must parse decimal strings and handle optional fields.

