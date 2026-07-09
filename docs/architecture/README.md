# Architecture Documentation Index

This directory is the design source of truth for the Metering Aggregation Platform.

| Document | Purpose |
|---|---|
| `01-problem-context-and-goals.md` | Business and operational goals. |
| `02-domain-model.md` | Domain hierarchy and aggregate keys. |
| `03-target-architecture.md` | End-to-end target architecture. |
| `04-ingestion-connectors.md` | Provider integration and canonical reading creation. |
| `05-canonical-reading-history.md` | Object-storage history and migration source-of-truth. |
| `06-metadata-projector.md` | Metadata projection, cache, and reprocessing triggers. |
| `07-flink-aggregation-model.md` | Flink state, metadata usage, and job separation. |
| `08-input-aggregation-semantics.md` | Input 15-minute calculation behaviour. |
| `09-measurement-aggregation-semantics.md` | Measurement 15-minute calculation behaviour. |
| `10-quality-calculation.md` | Quality calculation rules. |
| `11-rollups-and-granularity.md` | Hourly/daily/monthly/yearly rollup design. |
| `12-historical-reprocessing.md` | Reprocessing, concurrency, and dependency handling. |
| `13-reporting-api.md` | gRPC/streaming/reporting API design. |
| `14-storage-clickhouse.md` | ClickHouse table design. |
| `15-deployment-and-runtime.md` | Docker and cloud/Kubernetes mapping. |
| `16-scaling-cost-operational.md` | Scaling and operational constraints. |
| `17-migration-validation.md` | Old-vs-new validation plan. |
| `18-implementation-roadmap.md` | Build plan and milestones. |
