package com.metering.platform.compatibility;

import com.metering.platform.domain.CanonicalInputReading;
import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.InputMetadata;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementInputDependency;
import com.metering.platform.domain.MeasurementMetadata;
import com.metering.platform.domain.MeasurementRollupAggregate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

record GoldenScenario(
        String scenarioId,
        String description,
        ProvenanceType provenanceType,
        String legacySourceReference,
        String legacyMethodReferences,
        Instant fromInclusive,
        Instant toInclusive,
        Instant inputFromInclusive,
        Instant inputToInclusive,
        ZoneId measurementTimeZone,
        String verifiedBy,
        LocalDate verificationDate,
        String notes,
        List<InputMetadata> inputMetadata,
        List<CanonicalInputReading> canonicalReadings,
        List<InputAggregate15m> expectedInputAggregates,
        MeasurementMetadata measurementMetadata,
        List<MeasurementInputDependency> measurementDependencies,
        List<MeasurementAggregate15m> expectedMeasurementAggregates,
        List<MeasurementRollupAggregate> expectedRollups
) {
}
