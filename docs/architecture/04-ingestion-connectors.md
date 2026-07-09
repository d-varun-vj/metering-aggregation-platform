# Ingestion and Connector Framework

## Integration styles

The platform must support:

- WebSocket
- MQTT
- REST API polling
- persistent connections
- push-based integrations
- pull-based integrations

## Provider variability

Providers differ by:

- authentication
- device discovery
- telemetry retrieval
- pagination
- incremental sync
- payload format
- error handling
- rate limits
- retry requirements

## Configuration-driven areas

- endpoint URL
- HTTP method
- headers
- query/path/body templates
- standard authentication selection
- OAuth token URL/scope
- polling schedule
- static rate limits
- retry policy
- standard pagination
- cursor field
- simple payload field mapping
- unit conversion
- validation rules

## Pluggable extension points

- custom authentication/signing
- custom pagination
- cursor strategy
- device discovery
- payload parser
- provider error classifier
- adaptive rate limiting
- custom mapping function
- interpolation strategy
- quality calculation extension
- formula function extension

## Custom implementation cases

- proprietary binary protocol
- vendor SDK
- stateful multi-step provider workflow
- special encryption
- ambiguous provider data requiring custom interpretation

## Canonical reading creation

All provider data must become a canonical Input reading before aggregation.

Required fields:

```text
event_id
idempotency_key
client_id
physical_location_id
physical_group_id
device_id
subdevice_id
input_id
read_time_utc
ingestion_time_utc
value
unit
source_type
provider_id
connector_instance_id
source_record_id
operation
raw_payload_uri optional
raw_payload_hash optional
```

Kafka key:

```text
client_id + input_id
```

This gives per-Input ordering.

## Raw payload handling

A separate raw Kafka topic is not required by default. If raw payloads need audit or replay, archive them to object storage and reference them with `raw_payload_uri`.

Unmapped data should go to an unmapped/dead-letter topic and must not be aggregated.
