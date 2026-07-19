# Current Milestone

## Status

Ready for repository assessment and compatibility-core planning.

## Immediate objective

Have Codex inspect the current repository, run the complete Gradle test suite, compare existing implementation against the documented aggregation rules, and identify the smallest missing compatibility milestone.

Do not begin Kafka, Flink, ClickHouse, Spring Boot, or Kubernetes integration until the pure Java business behavior has a sufficient compatibility test suite.

## First Codex session

Ask Codex to:

1. read `AGENTS.md`, `README.md`, `docs/CONFIRMED_DECISIONS.md`, and relevant architecture documents;
2. run `./gradlew clean test`;
3. inventory every current module and implemented business rule;
4. identify contradictions between code and documentation;
5. propose the smallest next milestone and exact files involved;
6. make no changes during this assessment.

## Candidate next milestone after assessment

The default candidate is a golden compatibility test layer covering:

- inclusive quarter generation;
- incremental Input interpolation and edge readings;
- non-incremental bounded next-value selection;
- initial-value behavior;
- automatic and virtual Measurement sign/factor calculation;
- incremental `T+15m - T` consumption;
- all four Measurement quality calculations;
- incremental versus non-incremental rollup denominators;
- Measurement-timezone response timestamps, DST boundaries, and the legacy daily quality denominator of 96 for incremental Measurements.

The assessment may narrow or reorder this milestone based on code already present.

## Completion evidence

- focused module tests pass;
- `./gradlew clean test` passes;
- no infrastructure dependency enters the pure calculation modules;
- behavior is documented;
- the diff contains no unrelated refactoring.
