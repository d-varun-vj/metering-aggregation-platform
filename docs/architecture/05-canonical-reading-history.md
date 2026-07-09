# Canonical Reading History

## Purpose

Canonical reading history is the permanent replacement for legacy raw-reading storage.

It stores:

1. migrated historical readings
2. new live readings
3. correction/current state for future reprocessing

Kafka is not the long-term history store.

## Storage

Production:

```text
object storage + Parquet + Iceberg preferred
```

Local:

```text
MinIO + Parquet
```

## Logical tables

### canonical_input_reading_current

Used for aggregation and historical reprocessing.

Logical key:

```text
client_id + input_id + read_time_utc
```

Contains the latest effective reading.

### canonical_input_reading_versions

Used for correction/audit trace.

Initial retention:

```text
keep current + maximum 2 versions
```

This may be adjusted later based on cost.

## Retention

Initial retention:

```text
3 years
```

May be reduced later.

## Partitioning

Recommended partitioning:

```text
client_id
year
month
day
```

Recommended clustering/sorting:

```text
input_id
read_time_utc
```

Optional partitioning:

```text
input_hash_bucket = hash(input_id) % N
```

## Correction rules

Duplicate same key and same value:

```text
ignore
```

Same key with different value:

```text
write latest version to current
keep previous version up to retention count
trigger reaggregation for affected Input and dependent Measurements
```

## One-time migration

Historical legacy readings are migrated once:

```text
legacy source
  -> backfill exporter
  -> Kafka input.reading.backfill.v1
  -> canonical history writer
  -> object storage
  -> backfill aggregation
```

After migration, legacy raw reading storage is not used by the new platform.
