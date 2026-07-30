# Next Steps

## Immediate bounded milestone

Expand aggregate-response compatibility evidence before adding a network
service:

1. obtain legacy API/database exports for partial aggregate ranges and wholly
   absent buckets;
2. resolve and test the two aggregate-series summary quality fields;
3. add quarter-edge compatibility queries only after their exact response
   contract is represented in protobuf;
4. then add a thin stateless gRPC transport around the proven boundary;
5. keep production calculation behavior unchanged.

## Following milestones

1. Add reporting pagination/streaming and operational query limits.
2. Build the live Input Flink adapter around the unchanged pure core.
3. Build the dependent Measurement adapter and dirty-rollup refresh flow.
4. Add metadata projection and historical orchestration.

Kafka/Flink work must not begin by changing or duplicating the verified
calculation algorithms.
