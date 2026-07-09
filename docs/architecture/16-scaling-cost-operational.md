# Scaling and Operational Strategy

## Scaling keys

Input live stream key:

```text
client_id + input_id
```

Measurement job key:

```text
client_id + measurement_id + read_time
```

## Measurement fan-in

Large Measurements can have hundreds of Inputs.

Contribution evaluations:

```text
E * B

E = total Measurement-to-Input dependency edges
B = number of 15-minute buckets
```

For a 61-day range:

```text
B = 5,856 or 5,857 depending on inclusive endpoint
```

## Historical concurrency

Initial settings:

```text
input historical concurrency = 10
measurement historical concurrency = 10
```

Tune based on:

- object storage throughput
- ClickHouse write pressure
- Flink CPU/memory
- report latency
- cost

## Live SLA

Live aggregate availability target:

```text
within 15 minutes
```

Initial grace period:

```text
0 minutes
```

Late data updates already-calculated aggregates.

## Reporting during reprocessing

Default:

```text
serve latest available data with reprocessing status
```

Strict reports:

```text
async export can wait for relevant reprocessing partitions
```

## Cost control

- separate live and historical compute pools
- throttle historical writes
- coalesce dirty rollups
- precompute hourly for predictable reporting
- use ClickHouse compression/tiering for older data
- keep raw/canonical history in object storage
- avoid raw aggregation at report time
