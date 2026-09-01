package com.metering.aggregation.reporting.v1;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ReportingProtoRoundTripTest {

    private static final String DECIMAL_76_20 =
            "12345678901234567890123456789012345678901234567890123456.12345678901234567890";

    @Test
    void preservesExactDecimalStringsAndNullableMeasurementFields() throws Exception {
        QualityFields quality = QualityFields.newBuilder()
                .setValueInterpolatedQualityPercent("33.3333333333")
                .setValueIncompleteQualityPercent("66.6666666667")
                .setConsumptionInterpolatedQualityPercent("100.0000000000")
                .setConsumptionIncompleteQualityPercent("0.0000000000")
                .setQualityPercent("0.0000000000")
                .build();

        MeasurementPoint original = MeasurementPoint.newBuilder()
                .setReadTime("2025-10-26T02:00:00")
                .setReadTimeUtc("2025-10-26T00:00:00Z")
                .setTimeZone("Europe/Warsaw")
                .setValue(DECIMAL_76_20)
                .setConsumption("-0.00000000000000000001")
                .setQuality(quality)
                .build();

        MeasurementPoint decoded = MeasurementPoint.parseFrom(original.toByteArray());

        assertThat(decoded).isEqualTo(original);
        assertThat(decoded.hasValue()).isTrue();
        assertThat(decoded.hasConsumption()).isTrue();
        assertThat(decoded.getValue()).isEqualTo(DECIMAL_76_20);
        assertThat(decoded.getConsumption()).isEqualTo("-0.00000000000000000001");
        assertThat(decoded.getQuality().getValueInterpolatedQualityPercent())
                .isEqualTo("33.3333333333");
        assertThat(new BigDecimal(decoded.getValue()).toPlainString()).isEqualTo(DECIMAL_76_20);

        MeasurementPoint nullDecimals = MeasurementPoint.parseFrom(
                MeasurementPoint.newBuilder()
                        .setReadTime("2025-10-26T02:15:00")
                        .setReadTimeUtc("2025-10-26T00:15:00Z")
                        .setTimeZone("Europe/Warsaw")
                        .setQuality(quality)
                        .build()
                        .toByteArray());

        assertThat(nullDecimals.hasValue()).isFalse();
        assertThat(nullDecimals.hasConsumption()).isFalse();
    }

    @Test
    void preservesNullableRollupStatisticsAndScaleTenQuality() throws Exception {
        MeasurementAggregatePoint original = MeasurementAggregatePoint.newBuilder()
                .setBucketStart("2025-10-26T02:00:00")
                .setBucketStartUtc("2025-10-26T00:00:00Z")
                .setBucketEnd("2025-10-26T02:00:00")
                .setTimeZone("Europe/Warsaw")
                .setValue(DECIMAL_76_20)
                .setValuesCount(4)
                .setQuality(QualityFields.newBuilder()
                        .setValueInterpolatedQualityPercent("33.3333333333")
                        .setValueIncompleteQualityPercent("66.6666666667")
                        .setConsumptionInterpolatedQualityPercent("33.3333333333")
                        .setConsumptionIncompleteQualityPercent("66.6666666667")
                        .setQualityPercent("33.3333333333"))
                .build();

        MeasurementAggregatePoint decoded = MeasurementAggregatePoint.parseFrom(original.toByteArray());

        assertThat(decoded).isEqualTo(original);
        assertThat(decoded.hasValue()).isTrue();
        assertThat(decoded.hasConsumption()).isFalse();
        assertThat(decoded.hasMinConsumptionByReadTime()).isFalse();
        assertThat(decoded.hasMinConsumption()).isFalse();
        assertThat(decoded.hasMaxConsumption()).isFalse();
        assertThat(decoded.hasAvgConsumption()).isFalse();
        assertThat(decoded.getQuality().getQualityPercent()).isEqualTo("33.3333333333");
    }

    @Test
    void generatesTheReportingServiceDescriptorWithoutRuntimeFrameworkStubs() {
        assertThat(ReportingServiceProto.getDescriptor().getServices())
                .singleElement()
                .satisfies(service -> {
                    assertThat(service.getName()).isEqualTo("ReportingService");
                    assertThat(service.getMethods()).hasSize(10);
                });
    }

    @Test
    void preservesQuarterEdgeConfigurationAndOptionalEndpoints() throws Exception {
        GetMeasurementQuarterEdgesRequest request = GetMeasurementQuarterEdgesRequest.newBuilder()
                .setClientId(7)
                .setRange(TimeRange.newBuilder()
                        .setFromInclusive("2025-10-26T00:00:00Z")
                        .setToInclusive("2025-10-26T02:00:00Z"))
                .addMeasurements(MeasurementQuarterEdgeRequest.newBuilder()
                        .setMeasurementId(701)
                        .setAllowIncomplete(true))
                .build();

        GetMeasurementQuarterEdgesResponse response = GetMeasurementQuarterEdgesResponse.newBuilder()
                .addMeasurements(MeasurementQuarterEdges.newBuilder()
                        .setMeasurementId(701)
                        .setFrom(MeasurementPoint.newBuilder()
                                .setReadTimeUtc("2025-10-26T00:00:00Z")
                                .setTimeZone("Europe/Warsaw")))
                .build();

        assertThat(GetMeasurementQuarterEdgesRequest.parseFrom(request.toByteArray())).isEqualTo(request);
        MeasurementQuarterEdges decoded = GetMeasurementQuarterEdgesResponse.parseFrom(response.toByteArray())
                .getMeasurements(0);
        assertThat(decoded.hasFrom()).isTrue();
        assertThat(decoded.hasTo()).isFalse();
        assertThat(decoded.getFrom().getReadTimeUtc()).isEqualTo("2025-10-26T00:00:00Z");
    }
}
