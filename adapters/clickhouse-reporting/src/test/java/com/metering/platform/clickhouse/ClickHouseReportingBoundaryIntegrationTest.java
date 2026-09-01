package com.metering.platform.clickhouse;

import static org.assertj.core.api.Assertions.assertThat;

import com.metering.aggregation.reporting.v1.GetInputValuesRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementAggregatesRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementAggregatesResponse;
import com.metering.aggregation.reporting.v1.GetMeasurementConsumptionsRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementDataRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementQuarterEdgesRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementReadingsRequest;
import com.metering.aggregation.reporting.v1.MeasurementAggregatePoint;
import com.metering.aggregation.reporting.v1.MeasurementQuarterEdgeRequest;
import com.metering.aggregation.reporting.v1.MeasurementPoint;
import com.metering.aggregation.reporting.v1.TimeRange;
import com.metering.platform.domain.AggregationGranularity;
import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementRollupAggregate;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.clickhouse.ClickHouseContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class ClickHouseReportingBoundaryIntegrationTest {

    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");
    private static final List<String> DDL_FILES = List.of(
            "input_aggregate_15m_current.sql",
            "measurement_aggregate_15m_current.sql",
            "measurement_aggregate_hourly_current.sql",
            "measurement_aggregate_daily_current.sql",
            "measurement_aggregate_monthly_current.sql",
            "measurement_aggregate_yearly_current.sql");

    @Container
    private static final ClickHouseContainer CLICKHOUSE = new ClickHouseContainer(
            DockerImageName.parse("clickhouse/clickhouse-server:26.4.4.38"))
            .withDatabaseName("reporting_boundary")
            .withUsername("boundary_user")
            .withPassword("boundary_password");

    private static ClickHouseReportingBoundary boundary;

    @BeforeAll
    static void createSchemaAndFixtures() throws Exception {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            for (String ddlFile : DDL_FILES) {
                statement.execute(loadDdl(ddlFile));
            }
        }

        SqlConnectionProvider connections = ClickHouseReportingBoundaryIntegrationTest::connection;
        ClickHouseAggregateWriter writer = new ClickHouseAggregateWriter(connections);
        boundary = new ClickHouseReportingBoundary(connections);
        writeInputFixtures(writer);
        writeMeasurementFixtures(writer);
        writeRollupFixtures(writer);
    }

    @Test
    void writesAndReadsInputBusinessValuesWithInclusiveRangeAndClientScope() throws Exception {
        var response = boundary.getInputValues(GetInputValuesRequest.newBuilder()
                .setClientId(7)
                .addInputIds(700)
                .setRange(range("2025-10-26T00:00:00Z", "2025-10-26T00:00:00Z"))
                .build());

        assertThat(response.getSeriesList()).singleElement().satisfies(series -> {
            assertThat(series.getInputId()).isEqualTo(700);
            assertThat(series.getValuesList()).singleElement().satisfies(point -> {
                assertThat(point.getReadTimeUtc()).isEqualTo("2025-10-26T00:00:00Z");
                assertThat(point.getReadTimeLocal()).isEqualTo("2025-10-26T00:00:00");
                assertThat(point.getTimeZone()).isEqualTo("UTC");
                assertThat(point.getValue()).isEqualTo("11.12300000000000000000");
                assertThat(point.getInterpolated()).isTrue();
            });
        });

        assertThat(boundary.getInputValues(GetInputValuesRequest.newBuilder()
                .setClientId(8)
                .addInputIds(700)
                .setRange(range("2025-10-26T00:00:00Z", "2025-10-26T00:00:00Z"))
                .build()).getSeriesList()).isEmpty();

        try (Connection connection = connection(); Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT physical_location_id, physical_group_id, device_id, subdevice_id
                     FROM input_aggregate_15m_current
                     WHERE client_id = 7 AND input_id = 700
                     """)) {
            assertThat(result.next()).isTrue();
            assertThat(result.getLong(1)).isEqualTo(70);
            assertThat(result.getLong(2)).isEqualTo(71);
            assertThat(result.getLong(3)).isEqualTo(72);
            assertThat(result.getLong(4)).isEqualTo(73);
        }
    }

    @Test
    void preservesOptionalCommandProvenanceWithoutRequiringItForLiveWrites() throws Exception {
        try (Connection connection = connection(); Statement statement = connection.createStatement();
             ResultSet input = statement.executeQuery("""
                     SELECT isNull(command_id), calculation_run_id
                     FROM input_aggregate_15m_current
                     WHERE client_id = 7 AND input_id = 700
                     """)) {
            assertThat(input.next()).isTrue();
            assertThat(input.getBoolean(1)).isTrue();
            assertThat(input.getString(2)).isEqualTo("run-input-live");
            assertThat(input.next()).isFalse();
        }

        try (Connection connection = connection(); Statement statement = connection.createStatement();
             ResultSet measurement = statement.executeQuery("""
                     SELECT calculation_version, command_id, isNull(command_id), calculation_run_id
                     FROM measurement_aggregate_15m_current
                     WHERE client_id = 7
                       AND measurement_id = 701
                       AND read_time_utc = toDateTime64('2025-10-26 00:00:00.000', 3, 'UTC')
                     ORDER BY calculation_version
                     """)) {
            assertThat(measurement.next()).isTrue();
            assertThat(measurement.getLong(1)).isEqualTo(1);
            assertThat(measurement.getString(2)).isEqualTo("command-measurement-old");
            assertThat(measurement.getBoolean(3)).isFalse();
            assertThat(measurement.getString(4)).isEqualTo("run-measurement-old");

            assertThat(measurement.next()).isTrue();
            assertThat(measurement.getLong(1)).isEqualTo(2);
            assertThat(measurement.getString(2)).isNull();
            assertThat(measurement.getBoolean(3)).isTrue();
            assertThat(measurement.getString(4)).isEqualTo("run-measurement-live");
            assertThat(measurement.next()).isFalse();
        }
    }

    @Test
    void batchesEveryAggregateTypeWithOneConnectionPerOperationAndPreservesCurrentResults() throws Exception {
        AtomicInteger connectionsOpened = new AtomicInteger();
        ClickHouseAggregateWriter writer = new ClickHouseAggregateWriter(() -> {
            connectionsOpened.incrementAndGet();
            return connection();
        });
        Instant batchTime = Instant.parse("2025-10-26T04:00:00Z");

        writer.writeInputs(List.of(
                new InputAggregateWrite(
                        new InputAggregate15m(
                                7,
                                900,
                                batchTime,
                                new BigDecimal("1.12345678901234567890"),
                                BigDecimal.ZERO,
                                new BigDecimal("1.12345678901234567890"),
                                false),
                        InputStorageDimensions.empty(),
                        metadataWithoutCommand("batch-input-live", 1)),
                new InputAggregateWrite(
                        new InputAggregate15m(
                                7,
                                901,
                                batchTime,
                                new BigDecimal("2"),
                                BigDecimal.ZERO,
                                new BigDecimal("2"),
                                false),
                        new InputStorageDimensions(90L, 91L, 92L, 93L),
                        metadata("batch-input-historical", 1))));
        assertThat(connectionsOpened).hasValue(1);

        writer.writeMeasurements(List.of(
                new MeasurementAggregateWrite(
                        measurement(7, 901, batchTime.toString(), "1", "1", "100", "100", "100", "100"),
                        metadata("batch-measurement-old", 1)),
                new MeasurementAggregateWrite(
                        measurement(7, 901, batchTime.toString(), "2", "2", "100", "100", "100", "100"),
                        metadataWithoutCommand("batch-measurement-current", 2)),
                new MeasurementAggregateWrite(
                        measurement(7, 902, batchTime.toString(), "3", null, "50", "100", "0", "0"),
                        metadataWithoutCommand("batch-measurement-null", 1))));
        assertThat(connectionsOpened).hasValue(2);

        writer.writeRollups(List.of(
                new MeasurementRollupWrite(rollup(
                        911,
                        AggregationGranularity.HOURLY,
                        "2025-10-26T00:00:00Z",
                        "2025-10-26T01:00:00Z",
                        null,
                        null,
                        4,
                        4,
                        "33.3333333333"), metadata("batch-hourly", 1)),
                new MeasurementRollupWrite(rollup(
                        912,
                        AggregationGranularity.DAILY,
                        "2025-03-29T23:00:00Z",
                        "2025-03-30T22:00:00Z",
                        "12",
                        "3",
                        4,
                        92,
                        "100"), metadata("batch-daily", 1)),
                new MeasurementRollupWrite(rollup(
                        913,
                        AggregationGranularity.MONTHLY,
                        "2025-02-28T23:00:00Z",
                        "2025-03-31T22:00:00Z",
                        "20",
                        "5",
                        4,
                        2972,
                        "100"), metadata("batch-monthly", 1)),
                new MeasurementRollupWrite(rollup(
                        914,
                        AggregationGranularity.YEARLY,
                        "2023-12-31T23:00:00Z",
                        "2024-12-31T23:00:00Z",
                        "30",
                        "7.5",
                        4,
                        35136,
                        "100"), metadata("batch-yearly", 1))));
        assertThat(connectionsOpened).hasValue(3);

        try (Connection connection = connection(); Statement statement = connection.createStatement();
             ResultSet inputs = statement.executeQuery("""
                     SELECT count(), countIf(isNull(command_id)), countIf(command_id = 'command-batch-input-historical')
                     FROM input_aggregate_15m_current
                     WHERE client_id = 7 AND input_id IN (900, 901)
                     """)) {
            assertThat(inputs.next()).isTrue();
            assertThat(inputs.getLong(1)).isEqualTo(2);
            assertThat(inputs.getLong(2)).isEqualTo(1);
            assertThat(inputs.getLong(3)).isEqualTo(1);
        }

        var currentMeasurement = boundary.getMeasurementReadings(GetMeasurementReadingsRequest.newBuilder()
                .setClientId(7)
                .addMeasurementIds(901)
                .setRange(range(batchTime.toString(), batchTime.toString()))
                .setAllowIncomplete(false)
                .build());
        assertThat(currentMeasurement.getSeries(0).getValues(0).getValue())
                .isEqualTo("2.00000000000000000000");

        var nullConsumption = boundary.getMeasurementConsumptions(GetMeasurementConsumptionsRequest.newBuilder()
                .setClientId(7)
                .addMeasurementIds(902)
                .setRange(range(batchTime.toString(), batchTime.toString()))
                .setAllowIncomplete(true)
                .build());
        assertThat(nullConsumption.getSeries(0).getValues(0).hasConsumption()).isFalse();

        String[] tables = {
                "measurement_aggregate_hourly_current",
                "measurement_aggregate_daily_current",
                "measurement_aggregate_monthly_current",
                "measurement_aggregate_yearly_current"
        };
        long[] measurementIds = {911, 912, 913, 914};
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            for (int index = 0; index < tables.length; index++) {
                try (ResultSet result = statement.executeQuery(
                        "SELECT count() FROM " + tables[index]
                                + " WHERE client_id = 7 AND measurement_id = " + measurementIds[index])) {
                    assertThat(result.next()).isTrue();
                    assertThat(result.getLong(1)).isEqualTo(1);
                }
            }
        }
    }

    @Test
    void readsOnlyTheLatestReplacementAndPreservesRepeatedWarsawHourIdentity() throws Exception {
        var response = boundary.getMeasurementReadings(GetMeasurementReadingsRequest.newBuilder()
                .setClientId(7)
                .addMeasurementIds(701)
                .setRange(range("2025-10-26T00:00:00Z", "2025-10-26T01:00:00Z"))
                .setAllowIncomplete(false)
                .build());

        assertThat(response.getSeriesList()).singleElement().satisfies(series -> {
            assertThat(series.getValuesList()).hasSize(2);
            assertThat(series.getValues(0).getValue()).isEqualTo("2.00000000000000000000");
            assertThat(series.getValues(0).getReadTime()).isEqualTo("2025-10-26T02:00:00");
            assertThat(series.getValues(0).getReadTimeUtc()).isEqualTo("2025-10-26T00:00:00Z");
            assertThat(series.getValues(1).getReadTime()).isEqualTo("2025-10-26T02:00:00");
            assertThat(series.getValues(1).getReadTimeUtc()).isEqualTo("2025-10-26T01:00:00Z");
            assertThat(series.getValues(0).hasConsumption()).isFalse();
            assertThat(series.getValues(1).hasConsumption()).isFalse();
        });
    }

    @Test
    void appliesEndpointSpecificIncompleteFiltering() throws Exception {
        TimeRange range = range("2025-10-26T00:00:00Z", "2025-10-26T02:00:00Z");

        var readings = boundary.getMeasurementReadings(GetMeasurementReadingsRequest.newBuilder()
                .setClientId(7)
                .addMeasurementIds(701)
                .setRange(range)
                .setAllowIncomplete(false)
                .build());
        assertThat(readings.getSeries(0).getValuesList())
                .extracting(MeasurementPoint::getReadTimeUtc)
                .containsExactly("2025-10-26T00:00:00Z", "2025-10-26T01:00:00Z");

        var consumptions = boundary.getMeasurementConsumptions(GetMeasurementConsumptionsRequest.newBuilder()
                .setClientId(7)
                .addMeasurementIds(701)
                .setRange(range)
                .setAllowIncomplete(false)
                .build());
        assertThat(consumptions.getSeries(0).getValuesList())
                .extracting(MeasurementPoint::getReadTimeUtc)
                .containsExactly("2025-10-26T00:00:00Z", "2025-10-26T02:00:00Z");
        assertThat(consumptions.getSeries(0).getValues(0).hasValue()).isFalse();
        assertThat(consumptions.getSeries(0).getValues(0).getConsumption())
                .isEqualTo("5.00000000000000000000");

        var combined = boundary.getMeasurementData(GetMeasurementDataRequest.newBuilder()
                .setClientId(7)
                .addMeasurementIds(701)
                .setRange(range)
                .setAllowIncomplete(false)
                .build());
        assertThat(combined.getSeries(0).getValuesList()).hasSize(2);
        assertThat(combined.getSeries(0).getValues(0).getConsumption())
                .isEqualTo("5.00000000000000000000");
        assertThat(combined.getSeries(0).getValues(1).hasConsumption()).isFalse();

        var unfiltered = boundary.getMeasurementData(GetMeasurementDataRequest.newBuilder()
                .setClientId(7)
                .addMeasurementIds(701)
                .setRange(range)
                .setAllowIncomplete(true)
                .build());
        assertThat(unfiltered.getSeries(0).getValuesList()).hasSize(3);
        assertThat(unfiltered.getSeries(0).getValues(2).getQuality().getValueIncompleteQualityPercent())
                .isEqualTo("50.0000000000");
    }

    @Test
    void readsSourceCompatibleQuarterEdgesWithPerMeasurementCompleteness() throws Exception {
        TimeRange range = range("2025-10-26T00:00:00Z", "2025-10-26T02:00:00Z");

        var completeOnly = boundary.getMeasurementQuarterEdges(GetMeasurementQuarterEdgesRequest.newBuilder()
                .setClientId(7)
                .setRange(range)
                .addMeasurements(MeasurementQuarterEdgeRequest.newBuilder().setMeasurementId(701))
                .build());
        assertThat(completeOnly.getMeasurementsList()).singleElement().satisfies(edges -> {
            assertThat(edges.getMeasurementId()).isEqualTo(701);
            assertThat(edges.getFrom().getReadTimeUtc()).isEqualTo("2025-10-26T00:00:00Z");
            assertThat(edges.getFrom().getValue()).isEqualTo("2.00000000000000000000");
            assertThat(edges.getFrom().getConsumption()).isEqualTo("5.00000000000000000000");
            assertThat(edges.getTo().getReadTimeUtc()).isEqualTo("2025-10-26T01:00:00Z");
            assertThat(edges.getTo().hasConsumption()).isFalse();
            assertThat(edges.getTo().getQuality().getValueIncompleteQualityPercent())
                    .isEqualTo("100.0000000000");
        });

        var includingIncomplete = boundary.getMeasurementQuarterEdges(GetMeasurementQuarterEdgesRequest.newBuilder()
                .setClientId(7)
                .setRange(range)
                .addMeasurements(MeasurementQuarterEdgeRequest.newBuilder()
                        .setMeasurementId(701)
                        .setAllowIncomplete(true))
                .build());
        assertThat(includingIncomplete.getMeasurements(0).getTo().getReadTimeUtc())
                .isEqualTo("2025-10-26T02:00:00Z");
    }

    @Test
    void mapsQuarterAggregatesAndPreservesNullConsumptionPresence() throws Exception {
        GetMeasurementAggregatesResponse response = aggregates(
                701, "15m", "2025-10-26T01:00:00Z", "2025-10-26T01:00:00Z", true);

        assertThat(response.getSeriesList()).singleElement().satisfies(series -> {
            assertThat(series.getInterpolatedQualityPercent()).isEmpty();
            assertThat(series.getIncompleteQualityPercent()).isEmpty();
            assertThat(series.getValuesList()).singleElement().satisfies(point -> {
                assertThat(point.getBucketStart()).isEqualTo("2025-10-26T02:00:00");
                assertThat(point.getBucketEnd()).isEqualTo("2025-10-26T02:15:00");
                assertThat(point.getBucketStartUtc()).isEqualTo("2025-10-26T01:00:00Z");
                assertThat(point.hasConsumption()).isFalse();
                assertThat(point.hasMinConsumption()).isFalse();
                assertThat(point.getValuesCount()).isEqualTo(1);
            });
        });
    }

    @Test
    void writesAndReadsEveryRollupTableWithExactNullAndTimezoneContracts() throws Exception {
        MeasurementAggregatePoint hourly = singlePoint(aggregates(
                801, "hourly", "2025-10-26T00:00:00Z", "2025-10-26T00:00:00Z", true));
        assertThat(hourly.getBucketStart()).isEqualTo("2025-10-26T02:00:00");
        assertThat(hourly.getBucketEnd()).isEqualTo("2025-10-26T02:00:00");
        assertThat(hourly.hasConsumption()).isFalse();
        assertThat(hourly.hasAvgConsumption()).isFalse();
        assertThat(hourly.getQuality().getConsumptionIncompleteQualityPercent())
                .isEqualTo("33.3333333333");
        assertThat(aggregates(
                801, "hourly", "2025-10-26T00:00:00Z", "2025-10-26T00:00:00Z", false)
                .getSeriesList()).isEmpty();

        MeasurementAggregatePoint daily = singlePoint(aggregates(
                802, "daily", "2025-03-29T23:00:00Z", "2025-03-29T23:00:00Z", false));
        assertThat(daily.getBucketStart()).isEqualTo("2025-03-30T00:00:00");
        assertThat(daily.getBucketEnd()).isEqualTo("2025-03-31T00:00:00");
        assertThat(daily.getConsumption()).isEqualTo("12.00000000000000000000");
        assertThat(daily.getAvgConsumption()).isEqualTo("3.00000000000000000000");

        assertThat(singlePoint(aggregates(
                803, "monthly", "2025-02-28T23:00:00Z", "2025-02-28T23:00:00Z", false))
                .getBucketEnd()).isEqualTo("2025-04-01T00:00:00");
        assertThat(singlePoint(aggregates(
                804, "yearly", "2023-12-31T23:00:00Z", "2023-12-31T23:00:00Z", false))
                .getBucketEnd()).isEqualTo("2025-01-01T00:00:00");
    }

    private static void writeInputFixtures(ClickHouseAggregateWriter writer) throws SQLException {
        writer.writeInput(
                new InputAggregate15m(
                        7,
                        700,
                        Instant.parse("2025-10-26T00:00:00Z"),
                        new BigDecimal("10.123"),
                        BigDecimal.ONE,
                        new BigDecimal("11.123"),
                        true),
                new InputStorageDimensions(70L, 71L, 72L, 73L),
                metadataWithoutCommand("input-live", 1));
    }

    private static void writeMeasurementFixtures(ClickHouseAggregateWriter writer) throws SQLException {
        writer.writeMeasurement(measurement(
                7, 701, "2025-10-26T00:00:00Z", "1", "4", "100", "100", "100", "100"),
                metadata("measurement-old", 1));
        writer.writeMeasurement(measurement(
                7, 701, "2025-10-26T00:00:00Z", "2", "5", "100", "100", "100", "100"),
                metadataWithoutCommand("measurement-live", 2));
        writer.writeMeasurement(measurement(
                7, 701, "2025-10-26T01:00:00Z", "3", null, "50", "100", "0", "0"),
                metadata("measurement-repeated", 1));
        writer.writeMeasurement(measurement(
                7, 701, "2025-10-26T02:00:00Z", "4", "7", "50", "50", "100", "100"),
                metadata("measurement-incomplete", 1));
        writer.writeMeasurement(measurement(
                8, 701, "2025-10-26T00:00:00Z", "999", "999", "100", "100", "100", "100"),
                metadata("other-client", 1));
    }

    private static void writeRollupFixtures(ClickHouseAggregateWriter writer) throws SQLException {
        writer.writeRollup(rollup(
                801,
                AggregationGranularity.HOURLY,
                "2025-10-26T00:00:00Z",
                "2025-10-26T01:00:00Z",
                null,
                null,
                4,
                4,
                "33.3333333333"), metadata("hourly", 1));
        writer.writeRollup(rollup(
                802,
                AggregationGranularity.DAILY,
                "2025-03-29T23:00:00Z",
                "2025-03-30T22:00:00Z",
                "12",
                "3",
                4,
                92,
                "100"), metadata("daily", 1));
        writer.writeRollup(rollup(
                803,
                AggregationGranularity.MONTHLY,
                "2025-02-28T23:00:00Z",
                "2025-03-31T22:00:00Z",
                "20",
                "5",
                4,
                2972,
                "100"), metadata("monthly", 1));
        writer.writeRollup(rollup(
                804,
                AggregationGranularity.YEARLY,
                "2023-12-31T23:00:00Z",
                "2024-12-31T23:00:00Z",
                "30",
                "7.5",
                4,
                35136,
                "100"), metadata("yearly", 1));
    }

    private static MeasurementAggregate15m measurement(
            long clientId,
            long measurementId,
            String instant,
            String value,
            String consumption,
            String valueInterpolated,
            String valueIncomplete,
            String consumptionInterpolated,
            String consumptionIncomplete
    ) {
        Instant utc = Instant.parse(instant);
        BigDecimal convenience = List.of(
                        decimal(valueInterpolated),
                        decimal(valueIncomplete),
                        decimal(consumptionInterpolated),
                        decimal(consumptionIncomplete))
                .stream()
                .min(BigDecimal::compareTo)
                .orElseThrow();
        return new MeasurementAggregate15m(
                clientId,
                70,
                71,
                measurementId,
                utc,
                LocalDateTime.ofInstant(utc, WARSAW),
                WARSAW,
                nullableDecimal(value),
                nullableDecimal(consumption),
                decimal(valueInterpolated),
                decimal(valueIncomplete),
                decimal(consumptionInterpolated),
                decimal(consumptionIncomplete),
                convenience);
    }

    private static MeasurementRollupAggregate rollup(
            long measurementId,
            AggregationGranularity granularity,
            String start,
            String end,
            String consumption,
            String average,
            long valuesCount,
            long expectedPoints,
            String quality
    ) {
        Instant startUtc = Instant.parse(start);
        Instant endUtc = Instant.parse(end);
        BigDecimal consumptionValue = nullableDecimal(consumption);
        BigDecimal averageValue = nullableDecimal(average);
        BigDecimal qualityValue = decimal(quality);
        BigDecimal qualitySum = qualityValue.multiply(BigDecimal.valueOf(expectedPoints));
        return new MeasurementRollupAggregate(
                7,
                70,
                71,
                measurementId,
                granularity,
                startUtc,
                endUtc,
                LocalDateTime.ofInstant(startUtc, WARSAW),
                LocalDateTime.ofInstant(endUtc, WARSAW),
                WARSAW,
                new BigDecimal("100"),
                consumptionValue,
                consumptionValue,
                consumptionValue,
                consumptionValue,
                averageValue,
                valuesCount,
                expectedPoints,
                qualitySum,
                qualitySum,
                qualitySum,
                qualitySum,
                qualityValue,
                qualityValue,
                qualityValue,
                qualityValue,
                qualityValue);
    }

    private GetMeasurementAggregatesResponse aggregates(
            long measurementId,
            String granularity,
            String from,
            String to,
            boolean allowIncomplete
    ) throws SQLException {
        return boundary.getMeasurementAggregates(GetMeasurementAggregatesRequest.newBuilder()
                .setClientId(7)
                .addMeasurementIds(measurementId)
                .setRange(range(from, to))
                .setGranularity(granularity)
                .setAllowIncomplete(allowIncomplete)
                .build());
    }

    private MeasurementAggregatePoint singlePoint(GetMeasurementAggregatesResponse response) {
        assertThat(response.getSeriesList()).hasSize(1);
        assertThat(response.getSeries(0).getValuesList()).hasSize(1);
        return response.getSeries(0).getValues(0);
    }

    private static AggregateWriteMetadata metadata(String suffix, long version) {
        Instant time = Instant.parse("2025-10-26T03:00:00Z").plusMillis(version);
        return new AggregateWriteMetadata("command-" + suffix, "run-" + suffix, version, time, time);
    }

    private static AggregateWriteMetadata metadataWithoutCommand(String suffix, long version) {
        Instant time = Instant.parse("2025-10-26T03:00:00Z").plusMillis(version);
        return new AggregateWriteMetadata(null, "run-" + suffix, version, time, time);
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    private static BigDecimal nullableDecimal(String value) {
        return value == null ? null : decimal(value);
    }

    private static TimeRange range(String from, String to) {
        return TimeRange.newBuilder().setFromInclusive(from).setToInclusive(to).build();
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(
                CLICKHOUSE.getJdbcUrl(),
                CLICKHOUSE.getUsername(),
                CLICKHOUSE.getPassword());
    }

    private static String loadDdl(String ddlFile) throws IOException {
        String resource = "/clickhouse/ddl/" + ddlFile;
        try (InputStream stream = ClickHouseReportingBoundaryIntegrationTest.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IOException("Missing DDL test resource: " + resource);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
