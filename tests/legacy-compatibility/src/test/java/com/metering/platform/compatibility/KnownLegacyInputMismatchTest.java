package com.metering.platform.compatibility;

import com.metering.platform.aggregation.InputAggregator;
import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.InputMetadata;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KnownLegacyInputMismatchTest {
    static final List<String> SCENARIOS = List.of(
            "incremental-input-single-reading-known-mismatch",
            "input-range-aligned-minute-seconds-known-mismatch"
    );

    private final GoldenFixtureLoader loader = new GoldenFixtureLoader();
    private final InputAggregator inputAggregator = new InputAggregator();

    @TestFactory
    Stream<DynamicTest> sourceVerifiedLegacyMismatchesRemainVisible() {
        return SCENARIOS.stream()
                .map(scenario -> DynamicTest.dynamicTest(scenario, () -> verifyKnownMismatch(scenario)));
    }

    private void verifyKnownMismatch(String scenarioName) {
        GoldenScenario scenario = loader.load(scenarioName);
        List<InputAggregate15m> actual = calculateInputs(scenario);

        assertThatThrownBy(() -> GoldenFixtureAssertions.assertInputAggregates(
                scenario.scenarioId(), scenario.expectedInputAggregates(), actual
        ))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("Golden compatibility mismatch")
                .hasMessageContaining("list size");

        switch (scenarioName) {
            case "incremental-input-single-reading-known-mismatch" -> verifySingleReading(scenario, actual);
            case "input-range-aligned-minute-seconds-known-mismatch" -> verifyEndRounding(scenario, actual);
            default -> throw new IllegalArgumentException("Unknown mismatch scenario " + scenarioName);
        }
    }

    private static void verifySingleReading(GoldenScenario scenario, List<InputAggregate15m> actual) {
        assertThat(scenario.expectedInputAggregates()).singleElement().satisfies(expected -> {
            assertThat(expected.readTimeUtc()).isEqualTo(Instant.parse("2025-05-01T00:00:00Z"));
            assertThat(expected.value()).isEqualByComparingTo(new BigDecimal("42"));
            assertThat(expected.interpolated()).isFalse();
        });
        assertThat(actual).isEmpty();
    }

    private static void verifyEndRounding(GoldenScenario scenario, List<InputAggregate15m> actual) {
        assertThat(scenario.expectedInputAggregates())
                .extracting(InputAggregate15m::readTimeUtc)
                .containsExactly(
                        Instant.parse("2025-05-01T00:00:00Z"),
                        Instant.parse("2025-05-01T00:15:00Z")
                );
        assertThat(actual)
                .extracting(InputAggregate15m::readTimeUtc)
                .containsExactly(
                        Instant.parse("2025-05-01T00:00:00Z"),
                        Instant.parse("2025-05-01T00:15:00Z"),
                        Instant.parse("2025-05-01T00:30:00Z")
                );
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
