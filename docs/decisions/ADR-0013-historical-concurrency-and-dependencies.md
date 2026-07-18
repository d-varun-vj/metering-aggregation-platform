# ADR-0013: Historical Concurrency and Input/Measurement Dependencies

## Status

Accepted

## Context

Historical reprocessing can be expensive and should not slow live aggregation. Input and Measurement reprocessing have different resource profiles and dependency ordering.

## Decision

Use separate concurrency limits:

```text
input historical concurrency = 10
measurement historical concurrency = 10
```

If an Input historical job is running, any overlapping dependent Measurement historical job must wait until the Input job completes. Live Input aggregation does not block Measurement historical jobs.

## Consequences

- Historical reprocessing is cost-controlled.
- Measurement reprocessing sees consistent Input aggregate data.
- The concurrency limits can be tuned after benchmark runs.
