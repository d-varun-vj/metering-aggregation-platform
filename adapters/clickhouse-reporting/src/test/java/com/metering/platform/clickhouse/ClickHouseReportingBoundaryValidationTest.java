package com.metering.platform.clickhouse;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.metering.aggregation.reporting.v1.GetInputValuesRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementAggregatesRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementQuarterEdgesRequest;
import com.metering.aggregation.reporting.v1.MeasurementQuarterEdgeRequest;
import com.metering.aggregation.reporting.v1.TimeRange;
import org.junit.jupiter.api.Test;

class ClickHouseReportingBoundaryValidationTest {

    private final ClickHouseReportingBoundary boundary = new ClickHouseReportingBoundary(
            () -> {
                throw new AssertionError("invalid requests must not open a connection");
            });

    @Test
    void rejectsMissingIdentityAndRangeBeforeOpeningAConnection() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> boundary.getInputValues(GetInputValuesRequest.getDefaultInstance()))
                .withMessageContaining("clientId");

        GetInputValuesRequest missingRange = GetInputValuesRequest.newBuilder()
                .setClientId(1)
                .addInputIds(10)
                .build();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> boundary.getInputValues(missingRange))
                .withMessageContaining("range");
    }

    @Test
    void rejectsReversedOrSubMillisecondRanges() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> boundary.getInputValues(inputRequest(
                        "2025-01-01T00:15:00Z", "2025-01-01T00:00:00Z")))
                .withMessageContaining("must not be after");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> boundary.getInputValues(inputRequest(
                        "2025-01-01T00:00:00.000001Z", "2025-01-01T00:15:00Z")))
                .withMessageContaining("DateTime64(3)");
    }

    @Test
    void rejectsUnknownAggregateGranularity() {
        GetMeasurementAggregatesRequest request = GetMeasurementAggregatesRequest.newBuilder()
                .setClientId(1)
                .addMeasurementIds(10)
                .setRange(range("2025-01-01T00:00:00Z", "2025-01-01T01:00:00Z"))
                .setGranularity("weekly")
                .build();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> boundary.getMeasurementAggregates(request))
                .withMessageContaining("15m, hourly, daily, monthly, yearly");
    }

    @Test
    void rejectsEmptyOrDuplicateQuarterEdgeMeasurementsBeforeOpeningAConnection() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> boundary.getMeasurementQuarterEdges(
                        GetMeasurementQuarterEdgesRequest.newBuilder()
                                .setClientId(1)
                                .setRange(range("2025-01-01T00:00:00Z", "2025-01-01T01:00:00Z"))
                                .build()))
                .withMessageContaining("measurements must not be empty");

        GetMeasurementQuarterEdgesRequest duplicateMeasurements = GetMeasurementQuarterEdgesRequest.newBuilder()
                .setClientId(1)
                .setRange(range("2025-01-01T00:00:00Z", "2025-01-01T01:00:00Z"))
                .addMeasurements(MeasurementQuarterEdgeRequest.newBuilder().setMeasurementId(10))
                .addMeasurements(MeasurementQuarterEdgeRequest.newBuilder().setMeasurementId(10).setAllowIncomplete(true))
                .build();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> boundary.getMeasurementQuarterEdges(duplicateMeasurements))
                .withMessageContaining("same measurement more than once");
    }

    private GetInputValuesRequest inputRequest(String from, String to) {
        return GetInputValuesRequest.newBuilder()
                .setClientId(1)
                .addInputIds(10)
                .setRange(range(from, to))
                .build();
    }

    private TimeRange range(String from, String to) {
        return TimeRange.newBuilder()
                .setFromInclusive(from)
                .setToInclusive(to)
                .build();
    }
}
