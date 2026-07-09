# Problem Context and Goals

## Business domain

The platform collects telemetry from utility metering devices and turns it into reporting-ready aggregates.

A client owns one or more physical locations. A physical location contains physical groups. A physical group contains devices. A device contains subdevices. A subdevice exposes one or more Inputs. An Input is a metering point.

Examples of Inputs:

- Electricity
- Water
- Heat
- Gas
- Steam
- Cooling

A Measurement represents one or more Inputs.

Measurement types:

1. **Automatic Measurement**: derived from one Input.
2. **Virtual Measurement**: derived from multiple Inputs using sign/factor rules initially.

Initial formula behaviour:

```text
measurement_value = SUM(input_value * factor * sign)

PLUS  = +1
MINUS = -1
```

Future formula support may become configurable, but the first production implementation must preserve the current sign/factor behaviour.

## Current scale

Approximate current scale:

- devices: about 8,000
- Inputs: about 60,000
- Measurements: about 80,000

Large virtual Measurements can have 100–400 Inputs. The largest observed Measurement has about 419 Inputs.

The design must support future growth to:

- millions of devices
- millions of Inputs
- hundreds of thousands of Measurements
- billions of telemetry readings
- thousands of clients/customers

## Goals

- Preserve current aggregation results first.
- Store all old and new canonical readings cheaply for 3 years initially.
- Support live aggregation within 15 minutes.
- Support historical reaggregation without reading the legacy raw store.
- Ensure historical jobs do not slow live 15-minute aggregation.
- Serve reports only from precomputed aggregates.
- Support metadata changes that trigger full-range reprocessing.
- Keep UI/application migration as a later phase.

## Non-goals for the first phase

- Full UI migration.
- Changing business semantics.
- Optimizing away compatibility quirks before data matches.
- Using Kafka as long-term historical storage.
- Querying raw readings at report time.
