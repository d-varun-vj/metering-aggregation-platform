# Legacy Aggregation Compatibility Fixtures

## Purpose

`tests:legacy-compatibility` compares the pure-Java calculation core with
checked-in expectations that were derived independently from the legacy
`rhino-energy/aggregator` source or from an explicitly named specification.
It has no production source set, publishes no JAR, and contains no application
framework or persistence dependency.

`SPECIFICATION_ONLY` remains an allowed provenance classification, but the
current checked-in inventory contains none: all calculation fixtures are now
legacy database-export or legacy-code verified.

## Scenario structure

Fixtures live under:

```text
tests/legacy-compatibility/src/test/resources/golden/<scenario-id>/
```

Every scenario has `fixture.properties` and may have these TSV files:

```text
fixture.properties
input-metadata.tsv
canonical-readings.tsv
expected-input-15m.tsv
measurement-metadata.tsv
measurement-dependencies.tsv
expected-measurement-15m.tsv
expected-rollups.tsv
```

A `LEGACY_DATABASE_EXPORT` Input scenario may instead retain the source
database exports without converting their expected values to TSV:

```text
input_value_filtered.csv
input_value_aggregator.csv
```

An end-to-end Measurement database scenario may additionally retain:

```text
measurement_input.csv
measurement_value_aggregator.csv
```

Such a scenario declares both required resources in `fixture.properties`:

```text
legacyInputReadingsFile=input_value_filtered.csv
legacyInputAggregatesFile=input_value_aggregator.csv
legacyMeasurementDependenciesFile=measurement_input.csv
legacyMeasurementAggregatesFile=measurement_value_aggregator.csv
```

The loader fails if either declared export is missing or empty.

The compatibility build copies the checked-in source exports unchanged
into the scenario resources. The loader maps the legacy columns to current
domain types, but the expected aggregate values and flags continue to come
directly from the legacy database export.

Files are UTF-8. The first non-comment line of a TSV is its header. Fields are
tab-separated and rows remain in deterministic comparison order. Lines
starting with `#` and blank lines are ignored.

## Value format

- UTC timestamps use ISO-8601 `Instant` text, for example
  `2025-05-01T10:00:00Z`.
- Local timestamps use ISO-8601 `LocalDateTime` text without an offset.
- Time zones use IANA `ZoneId` names such as `Europe/Warsaw`.
- Decimal values use plain decimal strings and are loaded as `BigDecimal`.
- TSV null is the literal `\N`. Properties use `NULL` where an optional value
  is absent because Java properties parsing treats backslashes as escapes.
- Enum values use the exact Java enum spelling, including
  `INCREMENTAL`, `NON_INCREMENTAL`, `PLUS`, `MINUS`, `AUTOMATIC`, `VIRTUAL`,
  `HOURLY`, `DAILY`, `MONTHLY`, and `YEARLY`.
- Booleans are `true` or `false`.

No fixture expectation is serialized from the new calculator.

### Legacy Input database-export columns

`input_value_filtered.csv` contains raw readings using:

```text
id,input_id,read_time,value,created,created_at,updated_at
```

`input_value_aggregator.csv` contains stored 15-minute Input aggregates using:

```text
id,input_id,read_time,value,interpolated,command_uuid,created_at,updated_at
```

Legacy `timestamp without time zone` text uses `yyyy-MM-dd HH:mm:ss`. The
loader places raw and aggregate timestamps on the same UTC axis for the pure
calculation comparison; this does not alter relative interpolation times.
Legacy booleans are the literal `t` and `f`.

`measurement_input.csv` uses:

```text
id,measurement_id,input_id,sign,factor,created_at,updated_at
```

`measurement_value_aggregator.csv` uses:

```text
id,measurement_id,read_time,value,consumption,
interpolated_quality,incomplete_quality,command_uuid,created_at,updated_at,
consumption_interpolated_quality,consumption_incomplete_quality
```

The loader supports quoted CSV cells and legacy `+00` offset timestamps.
Legacy quality ratios are multiplied by 100 when constructing the current
percentage representation. The four detailed legacy fields remain the source
of truth; the fixture's generic convenience quality is their minimum.

## TSV columns

### `input-metadata.tsv`

```text
clientId
physicalLocationId
physicalGroupId
deviceId
subdeviceId
inputId
unit
behaviour
expectedIntervalSeconds
initialValue
multiplicand
startDateInclusiveUtc
endDateInclusiveUtc
active
```

### `canonical-readings.tsv`

```text
clientId
inputId
readTimeUtc
value
unit
```

Test-only deterministic defaults fill transport fields that do not affect
calculation, including event IDs, ingestion time, provider fields, operation,
and `LEGACY_BACKFILL` source type.

### `expected-input-15m.tsv`

```text
clientId
inputId
readTimeUtc
baseValue
initialValue
value
interpolated
```

`baseValue` corresponds to the legacy stored quarter value. `value` is the
business-visible value after `initialValue` is added.

### `measurement-metadata.tsv`

```text
clientId
locationId
groupId
measurementId
kind
behaviour
timeZone
startDateInclusiveUtc
endDateInclusiveUtc
active
```

### `measurement-dependencies.tsv`

```text
inputId
sign
factor
required
```

### `expected-measurement-15m.tsv`

```text
clientId
locationId
groupId
measurementId
readTimeUtc
readTimeLocal
timeZone
value
consumption
valueInterpolatedQualityPercent
valueIncompleteQualityPercent
consumptionInterpolatedQualityPercent
consumptionIncompleteQualityPercent
qualityPercent
```

### `expected-rollups.tsv`

The columns match `MeasurementRollupAggregate` in record order:

```text
clientId
locationId
groupId
measurementId
granularity
bucketStartUtc
bucketEndUtc
bucketStartLocal
bucketEndLocal
timeZone
value
consumption
minConsumptionByReadTime
minConsumption
maxConsumption
avgConsumption
valuesCount
expected15mPoints
valueIncompleteQualitySum
valueInterpolatedQualitySum
consumptionIncompleteQualitySum
consumptionInterpolatedQualitySum
valueIncompleteQualityPercent
valueInterpolatedQualityPercent
consumptionIncompleteQualityPercent
consumptionInterpolatedQualityPercent
qualityPercent
```

## Provenance

Every `fixture.properties` must contain:

```text
scenarioId
description
provenanceType
legacySourceReference
legacyMethodReferences
fromInclusive
toInclusive
measurementTimeZone
verifiedBy
verificationDate
notes
```

`inputFromInclusive` and `inputToInclusive` may define a wider Input
calculation range than the Measurement comparison range. This is used for
incremental Measurements that require Input points after the requested final
Measurement quarter.

Allowed provenance values are:

- `LEGACY_EXECUTION_EXPORT`
- `LEGACY_DATABASE_EXPORT`
- `LEGACY_CODE_VERIFIED`
- `SPECIFICATION_ONLY`

Only the first three are legacy-verified. A fixture calculated by the current
implementation must never be assigned one of those classifications.

`LEGACY_CODE_VERIFIED` requires a traceable legacy production condition or
formula plus corroborating legacy tests where available. The expected values
must be calculated from those sources before the fixture is run against the
new code.

## Execution flow

For scenarios with Input metadata, the test:

1. loads Input metadata and canonical readings;
2. invokes `InputAggregator` for the inclusive fixture range;
3. orders rows by `inputId`, then `readTimeUtc`;
4. compares the complete result with `expected-input-15m.tsv`.

For scenarios with Measurement dependencies, it then:

1. passes the calculated Input rows to `MeasurementAggregator`;
2. compares the complete ordered Measurement result with
   `expected-measurement-15m.tsv`.

For scenarios with rollups, it independently invokes
`MeasurementRollupAggregator` for all four granularities and compares each
complete ordered result with `expected-rollups.tsv`.

Comparisons detect row-count, order, timestamp, timezone, null-versus-zero,
interpolation, value, consumption, all four quality fields, and rollup
statistic differences. Decimal values are compared numerically. Scale is also
checked for legacy scale-10 Input interpolation and scale-10 rollup division.
Failures produce a field-level diff.

## Current validation progress

Thirteen scenarios are checked in:

| Provenance | Count | Scenarios |
|---|---:|---|
| `LEGACY_EXECUTION_EXPORT` | 0 | None available locally |
| `LEGACY_DATABASE_EXPORT` | 2 | Incremental Input `21202505169`; automatic incremental Measurement `21202505171` built from that Input |
| `LEGACY_CODE_VERIFIED` | 11 | Eight Input/Measurement calculation scenarios plus normal, Warsaw spring-DST, and Warsaw autumn-DST rollups |
| `SPECIFICATION_ONLY` | 0 | None |

All eleven legacy-code-verified fixtures and both database-export fixtures
currently match the pure-Java core. The Input database export
independently proves an Input reporting interval of 600 seconds: all 257 legacy
`interpolated=true` rows occur when the bounding-reading gap is strictly
greater than 900 seconds.

The Measurement database export matches all 1,482 rows end to end after the
current calculator recreates all 1,484 Input rows. It proves `PLUS × 1`,
incremental `T+15m - T` consumption, current-point value quality, two-point
consumption quality, and all four normalized quality fields for complete Input
pairs, including interpolated endpoints.

Two formerly mismatching `LEGACY_CODE_VERIFIED` scenarios now run through the
normal golden comparator:

- one incremental raw reading at `00:10` produces the legacy `00:00` row;
- a range ending at `00:15:30` ends at `00:15` in both implementations.

The incomplete incremental Measurement fixture independently proves that
consumption uses only complete per-Input endpoint pairs and verifies all four
quality percentages.

The three rollup scenarios are now `LEGACY_CODE_VERIFIED`. Their expectations
come from the production continuous-aggregate SQL,
`AggregatedMeasurementValueAggregator`, `BaseContinuousAggregate`, and
`ContinuousAggregateMapper`; they verify elapsed denominators 96/92/100 and
the legacy day/month/year integral materialized-quality conversion.

This is selected-fixture evidence, not a claim of complete legacy
compatibility. See [OPEN-DISCREPANCIES.md](OPEN-DISCREPANCIES.md) for resolved
items and remaining evidence limits.

## Adding a scenario

1. Identify the legacy execution export, database export, or exact source
   methods before writing expected values.
2. Create the scenario directory and complete provenance properties.
3. Add only the applicable TSV files.
4. Calculate expected values independently from the declared provenance.
5. Add matching scenario IDs to `LegacyGoldenCompatibilityTest.SCENARIOS`.
6. Update the expected provenance counts in `GoldenFixtureLoaderTest`.
7. If the verified fixture exposes a production mismatch, document and review
   it before changing calculation behavior.

## Commands

```bash
./gradlew :tests:legacy-compatibility:test
./gradlew clean test
./gradlew :tests:legacy-compatibility:dependencies \
  --configuration testRuntimeClasspath
```

In an environment where the default Gradle cache cannot load its native
library, use a temporary Gradle home:

```bash
GRADLE_USER_HOME=/private/tmp/metering-aggregation-gradle-java17 \
  ./gradlew --no-daemon :tests:legacy-compatibility:test
```
