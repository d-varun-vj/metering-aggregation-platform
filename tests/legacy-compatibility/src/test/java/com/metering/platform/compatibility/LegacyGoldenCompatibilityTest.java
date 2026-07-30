package com.metering.platform.compatibility;

import com.metering.platform.aggregation.InputAggregator;
import com.metering.platform.aggregation.MeasurementAggregator;
import com.metering.platform.aggregation.MeasurementRollupAggregator;
import com.metering.platform.domain.AggregationGranularity;
import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.InputMetadata;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementRollupAggregate;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

class LegacyGoldenCompatibilityTest {
    static final List<String> SCENARIOS = List.of(
            "incremental-input-boundaries-initial",
            "non-incremental-strict-next",
            "automatic-non-incremental-measurement",
            "virtual-plus-minus-factor-partial",
            "incremental-measurement-complete-pairs",
            "incremental-measurement-incomplete-pair",
            "incremental-input-single-reading-known-mismatch",
            "input-range-aligned-minute-seconds-known-mismatch",
            "input-21202505169-database-export",
            "measurement-21202505171-database-export",
            "normal-day-rollup",
            "warsaw-spring-dst-rollup",
            "warsaw-autumn-dst-rollup"
    );

    private final GoldenFixtureLoader loader = new GoldenFixtureLoader();
    private final InputAggregator inputAggregator = new InputAggregator();
    private final MeasurementAggregator measurementAggregator = new MeasurementAggregator();
    private final MeasurementRollupAggregator rollupAggregator = new MeasurementRollupAggregator();

    @TestFactory
    Stream<DynamicTest> checkedInGoldenFixturesMatch() {
        return SCENARIOS.stream()
                .map(scenario -> DynamicTest.dynamicTest(scenario, () -> matchesCheckedInGoldenFixture(scenario)));
    }

    private void matchesCheckedInGoldenFixture(String scenarioName) {
        GoldenScenario scenario = loader.load(scenarioName);
        List<InputAggregate15m> actualInputs = calculateInputs(scenario);
        if (!scenario.expectedInputAggregates().isEmpty()) {
            GoldenFixtureAssertions.assertInputAggregates(
                    scenario.scenarioId(), scenario.expectedInputAggregates(), actualInputs
            );
        }

        List<MeasurementAggregate15m> rollupSource = scenario.expectedMeasurementAggregates();
        if (scenario.measurementMetadata() != null && !scenario.measurementDependencies().isEmpty()) {
            Map<Long, InputMetadata> inputMetadataById = scenario.inputMetadata().stream()
                    .collect(Collectors.toMap(InputMetadata::inputId, Function.identity()));
            List<MeasurementAggregate15m> actualMeasurements = measurementAggregator.aggregate(
                    scenario.measurementMetadata(), scenario.measurementDependencies(), inputMetadataById,
                    actualInputs, scenario.fromInclusive(), scenario.toInclusive()
            );
            GoldenFixtureAssertions.assertMeasurementAggregates(
                    scenario.scenarioId(), scenario.expectedMeasurementAggregates(), actualMeasurements
            );
            rollupSource = actualMeasurements;
        }

        if (!scenario.expectedRollups().isEmpty()) {
            for (AggregationGranularity granularity : EnumSet.allOf(AggregationGranularity.class)) {
                List<MeasurementRollupAggregate> expected = scenario.expectedRollups().stream()
                        .filter(row -> row.granularity() == granularity)
                        .toList();
                List<MeasurementRollupAggregate> actual = rollupAggregator.aggregate(
                        scenario.measurementMetadata(), granularity, rollupSource,
                        scenario.fromInclusive(), scenario.toInclusive()
                );
                GoldenFixtureAssertions.assertRollups(
                        scenario.scenarioId() + "/" + granularity, expected, actual
                );
            }
        }
    }

    private List<InputAggregate15m> calculateInputs(GoldenScenario scenario) {
        List<InputAggregate15m> actual = new ArrayList<>();
        for (InputMetadata metadata : scenario.inputMetadata()) {
            actual.addAll(inputAggregator.aggregate(
                    metadata, scenario.canonicalReadings(),
                    scenario.inputFromInclusive(), scenario.inputToInclusive()
            ));
        }
        actual.sort(Comparator.comparingLong(InputAggregate15m::inputId)
                .thenComparing(InputAggregate15m::readTimeUtc));
        return List.copyOf(actual);
    }
}
