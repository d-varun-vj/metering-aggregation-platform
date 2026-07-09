# Historical Reprocessing

## Principles

- Historical reprocessing uses latest metadata.
- It does not use metadata valid during the historical time range.
- Metadata version is not stored on aggregate rows.
- Live aggregation must not be blocked by historical jobs.
- Historical jobs run in isolated resource pools.

## Input-affecting reprocessing

Triggered by:

- Input start/end changes
- Input initial value changes
- Input multiplicand changes
- Input incremental flag changes
- Input data correction
- metering point type change
- interpolation/quality policy change

Flow:

```text
canonical_input_reading_current
  -> rebuild Input 15m
  -> refresh Input rollups
  -> rebuild dependent Measurement 15m
  -> refresh Measurement rollups
```

Always read latest reading version from `canonical_input_reading_current`.

If Input start/end changes:

- aggregate from new start/end datetime
- remove or supersede current aggregate data outside the new Input start/end range

## Measurement-only reprocessing

Triggered by:

- Measurement start/end changes
- Measurement time zone changes
- factor/sign changes
- dependency add/remove
- formula changes
- Measurement quality weights

Flow:

```text
ClickHouse input_aggregate_15m_current
  -> rebuild Measurement 15m
  -> refresh Measurement rollups
```

Do not read object storage for Measurement-only changes.

## Full range

For metadata-triggered jobs:

```text
from = earliest available affected data
to = latest completed live 15-minute bucket
```

Ranges include both `from` and `to`.

## Concurrency

Separate concurrency settings:

```yaml
historical-processing:
  input:
    max-concurrency: 10
  measurement:
    max-concurrency: 10
```

Meaning:

- up to 10 independent Input historical jobs can run at once
- up to 10 independent Measurement historical jobs can run at once

## Dependency ordering

If a historical Input reprocessing job is running, any dependent Measurement historical job with overlapping time range waits until the Input job completes.

Live Input aggregation does not block Measurement historical reprocessing.

## Reporting during reprocessing

Default: serve latest available data with reprocessing status.

Strict/downloaded reports may choose:

- `LATEST_AVAILABLE`
- `WAIT_FOR_REPROCESSING`

Partition-level promotion is preferred so completed ranges become available before the entire job completes.

## Initial SLA

- live aggregation: within 15 minutes
- single Measurement reprocess: target minutes where possible
- large Measurement batch: within hours
- full client-scale historical reprocess: within 24 hours initially
