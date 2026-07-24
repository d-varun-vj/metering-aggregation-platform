package com.metering.platform.compatibility;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class GoldenFixtureLoaderTest {
    private final GoldenFixtureLoader loader = new GoldenFixtureLoader();

    @Test
    void everyScenarioHasCompleteProvenanceAndExpectedClassificationCounts() {
        List<GoldenScenario> scenarios = Stream.concat(
                        LegacyGoldenCompatibilityTest.SCENARIOS.stream(),
                        KnownLegacyInputMismatchTest.SCENARIOS.stream()
                )
                .map(loader::load)
                .toList();

        assertThat(scenarios).allSatisfy(scenario -> {
            assertThat(scenario.scenarioId()).isNotBlank();
            assertThat(scenario.description()).isNotBlank();
            assertThat(scenario.legacySourceReference()).isNotBlank();
            assertThat(scenario.legacyMethodReferences()).isNotBlank();
            assertThat(scenario.verifiedBy()).isNotBlank();
            assertThat(scenario.verificationDate()).isBeforeOrEqualTo(LocalDate.now());
            assertThat(scenario.notes()).isNotBlank();
        });
        assertThat(scenarios).filteredOn(s -> s.provenanceType() == ProvenanceType.LEGACY_EXECUTION_EXPORT).isEmpty();
        assertThat(scenarios).filteredOn(s -> s.provenanceType() == ProvenanceType.LEGACY_DATABASE_EXPORT).hasSize(2);
        assertThat(scenarios).filteredOn(s -> s.provenanceType() == ProvenanceType.LEGACY_CODE_VERIFIED).hasSize(7);
        assertThat(scenarios).filteredOn(s -> s.provenanceType() == ProvenanceType.SPECIFICATION_ONLY).hasSize(3);
    }

    @Test
    void nullMarkerRemainsExplicitAndIsNotAnEmptyString() {
        assertThat(GoldenFixtureLoader.NULL).isEqualTo("\\N");
        assertThat(GoldenFixtureLoader.NULL).isNotEmpty();
    }
}
