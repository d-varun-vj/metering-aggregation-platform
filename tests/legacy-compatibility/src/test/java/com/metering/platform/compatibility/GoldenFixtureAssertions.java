package com.metering.platform.compatibility;

import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementRollupAggregate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

final class GoldenFixtureAssertions {
    private GoldenFixtureAssertions() {
    }

    static void assertInputAggregates(
            String scenarioId,
            List<InputAggregate15m> expected,
            List<InputAggregate15m> actual
    ) {
        Diff diff = new Diff(scenarioId, "InputAggregate15m", expected.size(), actual.size());
        int compared = Math.min(expected.size(), actual.size());
        for (int index = 0; index < compared; index++) {
            InputAggregate15m e = expected.get(index);
            InputAggregate15m a = actual.get(index);
            String row = "row[" + index + "]";
            diff.field(row, "clientId", e.clientId(), a.clientId());
            diff.field(row, "inputId", e.inputId(), a.inputId());
            diff.field(row, "readTimeUtc", e.readTimeUtc(), a.readTimeUtc());
            diff.decimal(row, "baseValue", e.baseValue(), a.baseValue(), requiresScale(e.baseValue()));
            diff.decimal(row, "initialValue", e.initialValue(), a.initialValue(), false);
            diff.decimal(row, "value", e.value(), a.value(), requiresScale(e.value()));
            diff.field(row, "interpolated", e.interpolated(), a.interpolated());
        }
        diff.finish();
    }

    static void assertMeasurementAggregates(
            String scenarioId,
            List<MeasurementAggregate15m> expected,
            List<MeasurementAggregate15m> actual
    ) {
        Diff diff = new Diff(scenarioId, "MeasurementAggregate15m", expected.size(), actual.size());
        int compared = Math.min(expected.size(), actual.size());
        for (int index = 0; index < compared; index++) {
            MeasurementAggregate15m e = expected.get(index);
            MeasurementAggregate15m a = actual.get(index);
            String row = "row[" + index + "]";
            diff.field(row, "clientId", e.clientId(), a.clientId());
            diff.field(row, "locationId", e.locationId(), a.locationId());
            diff.field(row, "groupId", e.groupId(), a.groupId());
            diff.field(row, "measurementId", e.measurementId(), a.measurementId());
            diff.field(row, "readTimeUtc", e.readTimeUtc(), a.readTimeUtc());
            diff.field(row, "readTimeLocal", e.readTimeLocal(), a.readTimeLocal());
            diff.field(row, "timeZone", e.timeZone(), a.timeZone());
            diff.decimal(row, "value", e.value(), a.value(), false);
            diff.decimal(row, "consumption", e.consumption(), a.consumption(), false);
            diff.decimal(row, "valueInterpolatedQualityPercent", e.valueInterpolatedQualityPercent(), a.valueInterpolatedQualityPercent(), false);
            diff.decimal(row, "valueIncompleteQualityPercent", e.valueIncompleteQualityPercent(), a.valueIncompleteQualityPercent(), false);
            diff.decimal(row, "consumptionInterpolatedQualityPercent", e.consumptionInterpolatedQualityPercent(), a.consumptionInterpolatedQualityPercent(), false);
            diff.decimal(row, "consumptionIncompleteQualityPercent", e.consumptionIncompleteQualityPercent(), a.consumptionIncompleteQualityPercent(), false);
            diff.decimal(row, "qualityPercent", e.qualityPercent(), a.qualityPercent(), false);
        }
        diff.finish();
    }

    static void assertRollups(
            String scenarioId,
            List<MeasurementRollupAggregate> expected,
            List<MeasurementRollupAggregate> actual
    ) {
        Diff diff = new Diff(scenarioId, "MeasurementRollupAggregate", expected.size(), actual.size());
        int compared = Math.min(expected.size(), actual.size());
        for (int index = 0; index < compared; index++) {
            MeasurementRollupAggregate e = expected.get(index);
            MeasurementRollupAggregate a = actual.get(index);
            String row = "row[" + index + "]";
            diff.field(row, "clientId", e.clientId(), a.clientId());
            diff.field(row, "locationId", e.locationId(), a.locationId());
            diff.field(row, "groupId", e.groupId(), a.groupId());
            diff.field(row, "measurementId", e.measurementId(), a.measurementId());
            diff.field(row, "granularity", e.granularity(), a.granularity());
            diff.field(row, "bucketStartUtc", e.bucketStartUtc(), a.bucketStartUtc());
            diff.field(row, "bucketEndUtc", e.bucketEndUtc(), a.bucketEndUtc());
            diff.field(row, "bucketStartLocal", e.bucketStartLocal(), a.bucketStartLocal());
            diff.field(row, "bucketEndLocal", e.bucketEndLocal(), a.bucketEndLocal());
            diff.field(row, "timeZone", e.timeZone(), a.timeZone());
            diff.decimal(row, "value", e.value(), a.value(), false);
            diff.decimal(row, "consumption", e.consumption(), a.consumption(), false);
            diff.decimal(row, "minConsumptionByReadTime", e.minConsumptionByReadTime(), a.minConsumptionByReadTime(), false);
            diff.decimal(row, "minConsumption", e.minConsumption(), a.minConsumption(), false);
            diff.decimal(row, "maxConsumption", e.maxConsumption(), a.maxConsumption(), false);
            diff.decimal(row, "avgConsumption", e.avgConsumption(), a.avgConsumption(), true);
            diff.field(row, "valuesCount", e.valuesCount(), a.valuesCount());
            diff.field(row, "expected15mPoints", e.expected15mPoints(), a.expected15mPoints());
            diff.decimal(row, "valueIncompleteQualitySum", e.valueIncompleteQualitySum(), a.valueIncompleteQualitySum(), false);
            diff.decimal(row, "valueInterpolatedQualitySum", e.valueInterpolatedQualitySum(), a.valueInterpolatedQualitySum(), false);
            diff.decimal(row, "consumptionIncompleteQualitySum", e.consumptionIncompleteQualitySum(), a.consumptionIncompleteQualitySum(), false);
            diff.decimal(row, "consumptionInterpolatedQualitySum", e.consumptionInterpolatedQualitySum(), a.consumptionInterpolatedQualitySum(), false);
            diff.decimal(row, "valueIncompleteQualityPercent", e.valueIncompleteQualityPercent(), a.valueIncompleteQualityPercent(), true);
            diff.decimal(row, "valueInterpolatedQualityPercent", e.valueInterpolatedQualityPercent(), a.valueInterpolatedQualityPercent(), true);
            diff.decimal(row, "consumptionIncompleteQualityPercent", e.consumptionIncompleteQualityPercent(), a.consumptionIncompleteQualityPercent(), true);
            diff.decimal(row, "consumptionInterpolatedQualityPercent", e.consumptionInterpolatedQualityPercent(), a.consumptionInterpolatedQualityPercent(), true);
            diff.decimal(row, "qualityPercent", e.qualityPercent(), a.qualityPercent(), true);
        }
        diff.finish();
    }

    private static boolean requiresScale(BigDecimal value) {
        return value != null && value.scale() == 10;
    }

    private static final class Diff {
        private final String scenarioId;
        private final String type;
        private final StringBuilder differences = new StringBuilder();

        private Diff(String scenarioId, String type, int expectedSize, int actualSize) {
            this.scenarioId = scenarioId;
            this.type = type;
            if (expectedSize != actualSize) {
                differences.append("list size: expected ")
                        .append(expectedSize)
                        .append(" but was ")
                        .append(actualSize)
                        .append('\n');
            }
        }

        private void field(String row, String field, Object expected, Object actual) {
            if (!Objects.equals(expected, actual)) {
                add(row, field, expected, actual);
            }
        }

        private void decimal(String row, String field, BigDecimal expected, BigDecimal actual, boolean exactScale) {
            if (expected == null || actual == null) {
                if (expected != actual) {
                    add(row, field, expected, actual);
                }
                return;
            }
            if (expected.compareTo(actual) != 0) {
                add(row, field, expected.toPlainString(), actual.toPlainString());
                return;
            }
            if (exactScale && expected.scale() != actual.scale()) {
                add(row, field + " scale", expected.scale(), actual.scale());
            }
        }

        private void add(String row, String field, Object expected, Object actual) {
            differences.append(row).append('.').append(field)
                    .append(": expected <").append(expected)
                    .append("> but was <").append(actual).append(">\n");
        }

        private void finish() {
            if (!differences.isEmpty()) {
                throw new AssertionError("Golden compatibility mismatch in " + scenarioId + " for " + type + ":\n" + differences);
            }
        }
    }
}
