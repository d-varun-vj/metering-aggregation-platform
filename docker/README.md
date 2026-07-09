# Docker Local E2E Stack

This directory will host Docker Compose and service-specific Docker configuration.

Initial local stack:

- Kafka
- Kafka UI
- Flink JobManager
- Flink TaskManager
- ClickHouse
- MinIO
- PostgreSQL master-data simulator

The first Docker milestone should validate service connectivity and ClickHouse DDL loading. It should not block calculation-core development.
