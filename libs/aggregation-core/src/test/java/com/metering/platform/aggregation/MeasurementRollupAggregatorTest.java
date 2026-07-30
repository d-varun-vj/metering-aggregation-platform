package com.metering.platform.aggregation;

import com.metering.platform.domain.AggregationGranularity;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementKind;
import com.metering.platform.domain.MeasurementMetadata;
import com.metering.platform.domain.MeasurementRollupAggregate;
import com.metering.platform.domain.MetricBehaviour;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MeasurementRollupAggregatorTest {
    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");
    private static final BigDecimal FULL_QUALITY = new BigDecimal("100.00");

    private final MeasurementRollupAggregator aggregator = new MeasurementRollupAggregator();

    @Test
    void rollsUpAnHourUsingTimeOrderedValueConsumptionStatisticsAndFourQualities() {
        MeasurementAggregate15m first = row(
                "2025-05-01T10:00:00Z", "10", "3", "100", "100", "100", "100"
        );
        MeasurementAggregate15m second = row(
                "2025-05-01T10:15:00Z", "20", "1", "75", "100", "50", "25"
        );
        MeasurementAggregate15m third = row(
                "2025-05-01T10:30:00Z", "30", null, "50", "50", "0", "0"
        );
        MeasurementAggregate15m fourth = row(
                "2025-05-01T10:45:00Z", "40", "2", "25", "50", "50", "25"
        );

        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                List.of(third, first, fourth, second),
                "2025-05-01T10:00:00Z",
                "2025-05-01T10:45:00Z"
        );

        assertThat(rollup.value()).isEqualByComparingTo("10");
        assertThat(rollup.consumption()).isEqualByComparingTo("6");
        assertThat(rollup.minConsumptionByReadTime()).isEqualByComparingTo("3");
        assertThat(rollup.minConsumption()).isEqualByComparingTo("1");
        assertThat(rollup.maxConsumption()).isEqualByComparingTo("3");
        assertThat(rollup.avgConsumption()).isEqualTo(new BigDecimal("1.5000000000"));
        assertThat(rollup.valuesCount()).isEqualTo(4);
        assertThat(rollup.expected15mPoints()).isEqualTo(4);
        assertThat(rollup.valueIncompleteQualitySum()).isEqualByComparingTo("250");
        assertThat(rollup.valueIncompleteQualitySum().scale()).isEqualTo(10);
        assertThat(rollup.valueInterpolatedQualitySum()).isEqualByComparingTo("300");
        assertThat(rollup.consumptionIncompleteQualitySum()).isEqualByComparingTo("200");
        assertThat(rollup.consumptionInterpolatedQualitySum()).isEqualByComparingTo("150");
        assertThat(rollup.valueIncompleteQualityPercent()).isEqualTo(new BigDecimal("62.5000000000"));
        assertThat(rollup.valueInterpolatedQualityPercent()).isEqualTo(new BigDecimal("75.0000000000"));
        assertThat(rollup.consumptionIncompleteQualityPercent()).isEqualTo(new BigDecimal("50.0000000000"));
        assertThat(rollup.consumptionInterpolatedQualityPercent()).isEqualTo(new BigDecimal("37.5000000000"));
        assertThat(rollup.qualityPercent()).isEqualTo(new BigDecimal("37.5000000000"));
    }

    @Test
    void rollsUpNinetySixIncrementalRowsForANormalDay() {
        Instant start = Instant.parse("2025-04-30T22:00:00Z");
        List<MeasurementAggregate15m> rows = fullQualityRows(start, 96);

        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.DAILY,
                rows,
                start,
                start.plus(Duration.ofMinutes(95L * 15))
        );

        assertThat(rollup.valuesCount()).isEqualTo(96);
        assertThat(rollup.expected15mPoints()).isEqualTo(96);
        assertThat(rollup.consumption()).isEqualByComparingTo("96");
        assertThat(rollup.valueIncompleteQualityPercent()).isEqualTo(new BigDecimal("100.0000000000"));
        assertThat(rollup.bucketStartLocal()).isEqualTo(LocalDateTime.parse("2025-05-01T00:00:00"));
        assertThat(rollup.bucketEndLocal()).isEqualTo(LocalDateTime.parse("2025-05-02T00:00:00"));
    }

    @Test
    void nonIncrementalQualityUsesLegacyElapsedQuarterPoints() {
        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.NON_INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                List.of(
                        row("2025-05-01T10:00:00Z", "10", "1", "100", "100", "100", "100"),
                        row("2025-05-01T10:30:00Z", "20", "1", "50", "50", "50", "50")
                ),
                "2025-05-01T10:00:00Z",
                "2025-05-01T10:45:00Z"
        );

        assertThat(rollup.valuesCount()).isEqualTo(2);
        assertThat(rollup.expected15mPoints()).isEqualTo(4);
        assertThat(rollup.valueIncompleteQualityPercent()).isEqualTo(new BigDecimal("37.5000000000"));
        assertThat(rollup.qualityPercent()).isEqualTo(new BigDecimal("37.5000000000"));
    }

    @Test
    void missingRowsReduceIncrementalQualityAgainstExpectedPoints() {
        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                fullQualityRows(Instant.parse("2025-05-01T10:00:00Z"), 3),
                "2025-05-01T10:00:00Z",
                "2025-05-01T10:45:00Z"
        );

        assertThat(rollup.valuesCount()).isEqualTo(3);
        assertThat(rollup.expected15mPoints()).isEqualTo(4);
        assertThat(rollup.valueIncompleteQualityPercent()).isEqualTo(new BigDecimal("75.0000000000"));
        assertThat(rollup.consumptionInterpolatedQualityPercent()).isEqualTo(new BigDecimal("75.0000000000"));
    }

    @Test
    void averageDividesByValuesCountIncludingNullConsumptionRows() {
        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.NON_INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                List.of(
                        row("2025-05-01T10:00:00Z", "10", "1"),
                        row("2025-05-01T10:15:00Z", "20", null),
                        row("2025-05-01T10:30:00Z", "30", "1")
                ),
                "2025-05-01T10:00:00Z",
                "2025-05-01T10:30:00Z"
        );

        assertThat(rollup.consumption()).isEqualByComparingTo("2");
        assertThat(rollup.valuesCount()).isEqualTo(3);
        assertThat(rollup.avgConsumption()).isEqualTo(new BigDecimal("0.6666666667"));
    }

    @Test
    void allNullConsumptionProducesNullRollupStatistics() {
        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                List.of(
                        row("2025-05-01T10:00:00Z", "10", null),
                        row("2025-05-01T10:15:00Z", "20", null)
                ),
                "2025-05-01T10:00:00Z",
                "2025-05-01T10:15:00Z"
        );

        assertThat(rollup.consumption()).isNull();
        assertThat(rollup.minConsumptionByReadTime()).isNull();
        assertThat(rollup.minConsumption()).isNull();
        assertThat(rollup.maxConsumption()).isNull();
        assertThat(rollup.avgConsumption()).isNull();
        assertThat(rollup.valuesCount()).isEqualTo(2);
    }

    @Test
    void firstByTimeConsumptionRemainsNullWhenLaterConsumptionExists() {
        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.NON_INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                List.of(
                        row("2025-05-01T10:15:00Z", "20", "2"),
                        row("2025-05-01T10:00:00Z", "10", null)
                ),
                "2025-05-01T10:00:00Z",
                "2025-05-01T10:15:00Z"
        );

        assertThat(rollup.minConsumptionByReadTime()).isNull();
        assertThat(rollup.consumption()).isEqualByComparingTo("2");
        assertThat(rollup.minConsumption()).isEqualByComparingTo("2");
    }

    @Test
    void filtersByClientMeasurementAndInclusiveRange() {
        MeasurementMetadata measurement = metadata(MetricBehaviour.NON_INCREMENTAL, WARSAW);
        List<MeasurementAggregate15m> rows = List.of(
                row(10, 9001, "2025-05-01T10:30:00Z", "30", "1"),
                row(99, 9001, "2025-05-01T10:15:00Z", "999", "1"),
                row(10, 9999, "2025-05-01T10:15:00Z", "999", "1"),
                row(10, 9001, "2025-05-01T09:45:00Z", "-1", "1"),
                row(10, 9001, "2025-05-01T10:00:00Z", "10", "1"),
                row(10, 9001, "2025-05-01T10:45:00Z", "45", "1")
        );

        MeasurementRollupAggregate rollup = aggregateOne(
                measurement,
                AggregationGranularity.HOURLY,
                rows,
                "2025-05-01T10:00:00Z",
                "2025-05-01T10:30:00Z"
        );

        assertThat(rollup.clientId()).isEqualTo(10);
        assertThat(rollup.locationId()).isEqualTo(20);
        assertThat(rollup.groupId()).isEqualTo(30);
        assertThat(rollup.measurementId()).isEqualTo(9001);
        assertThat(rollup.valuesCount()).isEqualTo(2);
        assertThat(rollup.value()).isEqualByComparingTo("10");
    }

    @Test
    void calculatesHourlyDailyMonthlyAndYearlyBoundariesInLatestTimezone() {
        MeasurementMetadata measurement = metadata(MetricBehaviour.INCREMENTAL, WARSAW);
        MeasurementAggregate15m source = row("2025-05-15T10:15:00Z", "10", "1", ZoneId.of("UTC"));

        MeasurementRollupAggregate hourly = aggregateOne(
                measurement, AggregationGranularity.HOURLY, List.of(source), source.readTimeUtc(), source.readTimeUtc()
        );
        MeasurementRollupAggregate daily = aggregateOne(
                measurement, AggregationGranularity.DAILY, List.of(source), source.readTimeUtc(), source.readTimeUtc()
        );
        MeasurementRollupAggregate monthly = aggregateOne(
                measurement, AggregationGranularity.MONTHLY, List.of(source), source.readTimeUtc(), source.readTimeUtc()
        );
        MeasurementRollupAggregate yearly = aggregateOne(
                measurement, AggregationGranularity.YEARLY, List.of(source), source.readTimeUtc(), source.readTimeUtc()
        );

        assertBoundaries(hourly, "2025-05-15T10:00:00Z", "2025-05-15T11:00:00Z",
                "2025-05-15T12:00:00", "2025-05-15T13:00:00", 4);
        assertBoundaries(daily, "2025-05-14T22:00:00Z", "2025-05-15T22:00:00Z",
                "2025-05-15T00:00:00", "2025-05-16T00:00:00", 96);
        assertBoundaries(monthly, "2025-04-30T22:00:00Z", "2025-05-31T22:00:00Z",
                "2025-05-01T00:00:00", "2025-06-01T00:00:00", 31L * 96);
        assertBoundaries(yearly, "2024-12-31T23:00:00Z", "2025-12-31T23:00:00Z",
                "2025-01-01T00:00:00", "2026-01-01T00:00:00", 365L * 96);
        assertThat(hourly.timeZone()).isEqualTo(WARSAW);
    }

    @Test
    void springDstDayUsesLegacyNinetyTwoElapsedPointDenominator() {
        Instant start = Instant.parse("2025-03-29T23:00:00Z");
        List<MeasurementAggregate15m> actualLocalDayRows = fullQualityRows(start, 92);

        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.DAILY,
                actualLocalDayRows,
                start,
                start.plus(Duration.ofMinutes(91L * 15))
        );

        assertThat(Duration.between(rollup.bucketStartUtc(), rollup.bucketEndUtc())).isEqualTo(Duration.ofHours(23));
        assertBoundaries(rollup, "2025-03-29T23:00:00Z", "2025-03-30T22:00:00Z",
                "2025-03-30T00:00:00", "2025-03-31T00:00:00", 92);
        assertThat(rollup.valuesCount()).isEqualTo(92);
        assertThat(rollup.valueIncompleteQualityPercent()).isEqualTo(new BigDecimal("100.0000000000"));
    }

    @Test
    void autumnDstDayUsesLegacyOneHundredElapsedPointDenominator() {
        Instant start = Instant.parse("2025-10-25T22:00:00Z");
        List<MeasurementAggregate15m> actualLocalDayRows = fullQualityRows(start, 100);

        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.DAILY,
                actualLocalDayRows,
                start,
                start.plus(Duration.ofMinutes(99L * 15))
        );

        assertThat(Duration.between(rollup.bucketStartUtc(), rollup.bucketEndUtc())).isEqualTo(Duration.ofHours(25));
        assertBoundaries(rollup, "2025-10-25T22:00:00Z", "2025-10-26T23:00:00Z",
                "2025-10-26T00:00:00", "2025-10-27T00:00:00", 100);
        assertThat(rollup.valuesCount()).isEqualTo(100);
        assertThat(rollup.valueIncompleteQualityPercent()).isEqualTo(new BigDecimal("100.0000000000"));
    }

    @Test
    void autumnRepeatedLocalHourProducesTwoUtcIdentifiedHourlyBuckets() {
        List<MeasurementRollupAggregate> rollups = aggregator.aggregate(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                List.of(
                        row("2025-10-26T01:15:00Z", "20", "1"),
                        row("2025-10-26T00:15:00Z", "10", "1")
                ),
                Instant.parse("2025-10-26T00:00:00Z"),
                Instant.parse("2025-10-26T01:59:59Z")
        );

        assertThat(rollups).hasSize(2);
        assertThat(rollups).extracting(MeasurementRollupAggregate::bucketStartUtc).containsExactly(
                Instant.parse("2025-10-26T00:00:00Z"),
                Instant.parse("2025-10-26T01:00:00Z")
        );
        assertThat(rollups).extracting(MeasurementRollupAggregate::bucketStartLocal).containsExactly(
                LocalDateTime.parse("2025-10-26T02:00:00"),
                LocalDateTime.parse("2025-10-26T02:00:00")
        );
        assertThat(rollups).extracting(MeasurementRollupAggregate::bucketEndLocal).containsExactly(
                LocalDateTime.parse("2025-10-26T02:00:00"),
                LocalDateTime.parse("2025-10-26T03:00:00")
        );
    }

    @Test
    void leapYearFebruaryUsesTwentyNineNominalDays() {
        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.MONTHLY,
                List.of(row("2024-02-15T12:00:00Z", "10", "1")),
                "2024-02-15T12:00:00Z",
                "2024-02-15T12:00:00Z"
        );

        assertBoundaries(rollup, "2024-01-31T23:00:00Z", "2024-02-29T23:00:00Z",
                "2024-02-01T00:00:00", "2024-03-01T00:00:00", 29L * 96);
    }

    @Test
    void normalAndLeapYearsUseTheirNominalCalendarDayCounts() {
        MeasurementRollupAggregate normal = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.YEARLY,
                List.of(row("2023-06-01T12:00:00Z", "10", "1")),
                "2023-06-01T12:00:00Z",
                "2023-06-01T12:00:00Z"
        );
        MeasurementRollupAggregate leap = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.YEARLY,
                List.of(row("2024-06-01T12:00:00Z", "10", "1")),
                "2024-06-01T12:00:00Z",
                "2024-06-01T12:00:00Z"
        );

        assertThat(normal.expected15mPoints()).isEqualTo(365L * 96);
        assertThat(leap.expected15mPoints()).isEqualTo(366L * 96);
        assertThat(leap.bucketStartLocal()).isEqualTo(LocalDateTime.parse("2024-01-01T00:00:00"));
        assertThat(leap.bucketEndLocal()).isEqualTo(LocalDateTime.parse("2025-01-01T00:00:00"));
    }

    @Test
    void sparseNonIncrementalQualityStillUsesFourElapsedHourlyPoints() {
        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.NON_INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                List.of(
                        row("2025-05-01T10:00:00Z", "10", "1", "100", "100", "100", "100"),
                        row("2025-05-01T10:15:00Z", "20", "1", "0", "100", "0", "100"),
                        row("2025-05-01T10:30:00Z", "30", "1", "0", "0", "0", "0")
                ),
                "2025-05-01T10:00:00Z",
                "2025-05-01T10:30:00Z"
        );

        assertThat(rollup.valueIncompleteQualityPercent()).isEqualTo(new BigDecimal("25.0000000000"));
        assertThat(rollup.valueInterpolatedQualityPercent()).isEqualTo(new BigDecimal("50.0000000000"));
        assertThat(rollup.consumptionIncompleteQualityPercent()).isEqualTo(new BigDecimal("25.0000000000"));
        assertThat(rollup.consumptionInterpolatedQualityPercent()).isEqualTo(new BigDecimal("50.0000000000"));
        assertThat(rollup.qualityPercent()).isEqualTo(new BigDecimal("25.0000000000"));
    }

    @Test
    void dailyQualityPercentUsesLegacyIntegralContinuousAggregateSumMapping() {
        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.INCREMENTAL, ZoneId.of("UTC")),
                AggregationGranularity.DAILY,
                List.of(row(
                        "2025-05-01T00:00:00Z", "10", "1",
                        "50", "50", "50", "50"
                )),
                "2025-05-01T00:00:00Z",
                "2025-05-01T00:00:00Z"
        );

        assertThat(rollup.valueIncompleteQualitySum()).isEqualByComparingTo("50");
        assertThat(rollup.valueIncompleteQualityPercent())
                .isEqualTo(new BigDecimal("0.0000000000"));
    }

    @Test
    void nullSourceQualitiesContributeZero() {
        MeasurementAggregate15m nullQuality = new MeasurementAggregate15m(
                10, 20, 30, 9001,
                Instant.parse("2025-05-01T10:00:00Z"),
                LocalDateTime.parse("2025-05-01T10:00:00"),
                ZoneId.of("UTC"),
                BigDecimal.TEN,
                BigDecimal.ONE,
                null, null, null, null, null
        );

        MeasurementRollupAggregate rollup = aggregateOne(
                metadata(MetricBehaviour.NON_INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                List.of(nullQuality),
                nullQuality.readTimeUtc(),
                nullQuality.readTimeUtc()
        );

        assertThat(rollup.valueIncompleteQualitySum()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(rollup.valueInterpolatedQualitySum()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(rollup.consumptionIncompleteQualitySum()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(rollup.consumptionInterpolatedQualitySum()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(rollup.qualityPercent()).isEqualTo(new BigDecimal("0E-10"));
    }

    @Test
    void returnsOrderedBucketsAndNoEmptyBuckets() {
        List<MeasurementRollupAggregate> result = aggregator.aggregate(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.HOURLY,
                List.of(
                        row("2025-05-01T12:00:00Z", "30", "1"),
                        row("2025-05-01T10:00:00Z", "10", "1")
                ),
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T12:00:00Z")
        );

        assertThat(result).hasSize(2);
        assertThat(result).extracting(MeasurementRollupAggregate::bucketStartUtc).containsExactly(
                Instant.parse("2025-05-01T10:00:00Z"),
                Instant.parse("2025-05-01T12:00:00Z")
        );
    }

    @Test
    void emptySourceReturnsNoRollups() {
        assertThat(aggregator.aggregate(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.DAILY,
                List.of(),
                Instant.parse("2025-05-01T00:00:00Z"),
                Instant.parse("2025-05-01T23:59:59Z")
        )).isEmpty();
    }

    @Test
    void rejectsAReversedSourceRange() {
        assertThatThrownBy(() -> aggregator.aggregate(
                metadata(MetricBehaviour.INCREMENTAL, WARSAW),
                AggregationGranularity.DAILY,
                List.of(),
                Instant.parse("2025-05-02T00:00:00Z"),
                Instant.parse("2025-05-01T00:00:00Z")
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("toInclusive must be >= fromInclusive");
    }

    private MeasurementRollupAggregate aggregateOne(
            MeasurementMetadata measurement,
            AggregationGranularity granularity,
            List<MeasurementAggregate15m> rows,
            String from,
            String to
    ) {
        return aggregateOne(measurement, granularity, rows, Instant.parse(from), Instant.parse(to));
    }

    private MeasurementRollupAggregate aggregateOne(
            MeasurementMetadata measurement,
            AggregationGranularity granularity,
            List<MeasurementAggregate15m> rows,
            Instant from,
            Instant to
    ) {
        return aggregator.aggregate(measurement, granularity, rows, from, to).get(0);
    }

    private static MeasurementMetadata metadata(MetricBehaviour behaviour, ZoneId timeZone) {
        return new MeasurementMetadata(
                10, 20, 30, 9001,
                MeasurementKind.VIRTUAL,
                behaviour,
                timeZone,
                null,
                null,
                true
        );
    }

    private static List<MeasurementAggregate15m> fullQualityRows(Instant start, int count) {
        List<MeasurementAggregate15m> rows = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            Instant readTime = start.plus(Duration.ofMinutes(index * 15L));
            rows.add(row(readTime.toString(), Integer.toString(index), "1"));
        }
        return rows;
    }

    private static MeasurementAggregate15m row(String readTime, String value, String consumption) {
        return row(readTime, value, consumption, "100", "100", "100", "100");
    }

    private static MeasurementAggregate15m row(
            String readTime,
            String value,
            String consumption,
            ZoneId storedTimeZone
    ) {
        return row(10, 9001, readTime, value, consumption, storedTimeZone,
                FULL_QUALITY, FULL_QUALITY, FULL_QUALITY, FULL_QUALITY);
    }

    private static MeasurementAggregate15m row(
            String readTime,
            String value,
            String consumption,
            String valueIncompleteQuality,
            String valueInterpolatedQuality,
            String consumptionIncompleteQuality,
            String consumptionInterpolatedQuality
    ) {
        return row(
                10,
                9001,
                readTime,
                value,
                consumption,
                ZoneId.of("UTC"),
                decimal(valueIncompleteQuality),
                decimal(valueInterpolatedQuality),
                decimal(consumptionIncompleteQuality),
                decimal(consumptionInterpolatedQuality)
        );
    }

    private static MeasurementAggregate15m row(
            long clientId,
            long measurementId,
            String readTime,
            String value,
            String consumption
    ) {
        return row(clientId, measurementId, readTime, value, consumption, ZoneId.of("UTC"),
                FULL_QUALITY, FULL_QUALITY, FULL_QUALITY, FULL_QUALITY);
    }

    private static MeasurementAggregate15m row(
            long clientId,
            long measurementId,
            String readTime,
            String value,
            String consumption,
            ZoneId storedTimeZone,
            BigDecimal valueIncompleteQuality,
            BigDecimal valueInterpolatedQuality,
            BigDecimal consumptionIncompleteQuality,
            BigDecimal consumptionInterpolatedQuality
    ) {
        Instant instant = Instant.parse(readTime);
        BigDecimal sourceQuality = List.of(
                valueIncompleteQuality,
                valueInterpolatedQuality,
                consumptionIncompleteQuality,
                consumptionInterpolatedQuality
        ).stream().min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        return new MeasurementAggregate15m(
                clientId,
                999,
                888,
                measurementId,
                instant,
                LocalDateTime.ofInstant(instant, storedTimeZone),
                storedTimeZone,
                decimal(value),
                decimal(consumption),
                valueInterpolatedQuality,
                valueIncompleteQuality,
                consumptionInterpolatedQuality,
                consumptionIncompleteQuality,
                sourceQuality
        );
    }

    private static BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private static void assertBoundaries(
            MeasurementRollupAggregate rollup,
            String startUtc,
            String endUtc,
            String startLocal,
            String endLocal,
            long expected15mPoints
    ) {
        assertThat(rollup.bucketStartUtc()).isEqualTo(Instant.parse(startUtc));
        assertThat(rollup.bucketEndUtc()).isEqualTo(Instant.parse(endUtc));
        assertThat(rollup.bucketStartLocal()).isEqualTo(LocalDateTime.parse(startLocal));
        assertThat(rollup.bucketEndLocal()).isEqualTo(LocalDateTime.parse(endLocal));
        assertThat(rollup.expected15mPoints()).isEqualTo(expected15mPoints);
    }
}
