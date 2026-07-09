# ADR-0004: Use Flink Java 17 for Aggregation

## Status
Accepted

## Decision

Use Apache Flink with Java 17 for live and historical aggregation jobs.

## Rationale

Flink fits stateful event-time aggregation and bounded historical processing. Java allows reuse of current calculation semantics and shared libraries.

## Consequences

- Shared aggregation libraries target Java 17 compatibility.
- Other services may use newer Java versions if dependencies allow.
