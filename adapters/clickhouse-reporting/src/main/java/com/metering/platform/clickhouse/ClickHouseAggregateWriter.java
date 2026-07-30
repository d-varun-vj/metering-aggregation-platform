package com.metering.platform.clickhouse;

import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementRollupAggregate;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Objects;

public final class ClickHouseAggregateWriter {

    private static final long UINT32_MAX = 4_294_967_295L;

    private static final String INSERT_INPUT = """
            INSERT INTO input_aggregate_15m_current
            (
                client_id, physical_location_id, physical_group_id, device_id, subdevice_id, input_id,
                read_time_utc, base_value_without_initial, initial_value, value, interpolated,
                command_id, calculation_run_id, calculation_version, created_at, updated_at
            )
            VALUES (?, ?, ?, ?, ?, ?, fromUnixTimestamp64Milli(?), ?, ?, ?, ?, ?, ?, ?,
                    fromUnixTimestamp64Milli(?), fromUnixTimestamp64Milli(?))
            """;

    private static final String INSERT_MEASUREMENT = """
            INSERT INTO measurement_aggregate_15m_current
            (
                client_id, location_id, group_id, measurement_id,
                read_time_utc, read_time_local, time_zone, value, consumption,
                value_interpolated_quality_percent, value_incomplete_quality_percent,
                consumption_interpolated_quality_percent, consumption_incomplete_quality_percent,
                quality_percent, command_id, calculation_run_id, calculation_version, created_at, updated_at
            )
            VALUES (?, ?, ?, ?, fromUnixTimestamp64Milli(?), toDateTime64(?, 3), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    fromUnixTimestamp64Milli(?), fromUnixTimestamp64Milli(?))
            """;

    private static final String ROLLUP_COLUMNS = """
            (
                client_id, location_id, group_id, measurement_id,
                bucket_start_utc, bucket_end_utc, bucket_start_local, bucket_end_local, time_zone,
                value, consumption, min_consumption_by_read_time, min_consumption, max_consumption, avg_consumption,
                values_count, expected_15m_points,
                value_incomplete_quality_sum, value_interpolated_quality_sum,
                consumption_incomplete_quality_sum, consumption_interpolated_quality_sum,
                value_incomplete_quality_percent, value_interpolated_quality_percent,
                consumption_incomplete_quality_percent, consumption_interpolated_quality_percent, quality_percent,
                calculation_run_id, calculation_version, created_at, updated_at
            )
            VALUES (?, ?, ?, ?, fromUnixTimestamp64Milli(?), fromUnixTimestamp64Milli(?),
                    toDateTime64(?, 3), toDateTime64(?, 3), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    ?, ?, fromUnixTimestamp64Milli(?), fromUnixTimestamp64Milli(?))
            """;

    private final SqlConnectionProvider connectionProvider;

    public ClickHouseAggregateWriter(SqlConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider is required");
    }

    public void writeInput(
            InputAggregate15m aggregate,
            InputStorageDimensions dimensions,
            AggregateWriteMetadata metadata
    ) throws SQLException {
        Objects.requireNonNull(aggregate, "aggregate is required");
        Objects.requireNonNull(dimensions, "dimensions are required");
        Objects.requireNonNull(metadata, "metadata is required");
        requireUnsigned(aggregate.clientId(), "clientId");
        requireUnsigned(aggregate.inputId(), "inputId");
        requireCommandId(metadata);
        ClickHouseTimeContract.requireMillisecondPrecision(aggregate.readTimeUtc(), "readTimeUtc");

        try (Connection connection = connectionProvider.openConnection();
             PreparedStatement statement = connection.prepareStatement(INSERT_INPUT)) {
            int index = 1;
            statement.setLong(index++, aggregate.clientId());
            setNullableLong(statement, index++, dimensions.physicalLocationId());
            setNullableLong(statement, index++, dimensions.physicalGroupId());
            setNullableLong(statement, index++, dimensions.deviceId());
            setNullableLong(statement, index++, dimensions.subdeviceId());
            statement.setLong(index++, aggregate.inputId());
            statement.setLong(index++, aggregate.readTimeUtc().toEpochMilli());
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(
                    aggregate.baseValue(), "baseValue"));
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(
                    aggregate.initialValue(), "initialValue"));
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(
                    aggregate.value(), "value"));
            statement.setInt(index++, aggregate.interpolated() ? 1 : 0);
            statement.setString(index++, metadata.commandId());
            statement.setString(index++, metadata.calculationRunId());
            statement.setLong(index++, metadata.calculationVersion());
            statement.setLong(index++, metadata.createdAt().toEpochMilli());
            statement.setLong(index, metadata.updatedAt().toEpochMilli());
            statement.executeUpdate();
        }
    }

    public void writeMeasurement(
            MeasurementAggregate15m aggregate,
            AggregateWriteMetadata metadata
    ) throws SQLException {
        Objects.requireNonNull(aggregate, "aggregate is required");
        Objects.requireNonNull(metadata, "metadata is required");
        validateMeasurementIdentity(aggregate.clientId(), aggregate.locationId(), aggregate.groupId(), aggregate.measurementId());
        requireCommandId(metadata);
        ClickHouseTimeContract.requireMillisecondPrecision(aggregate.readTimeUtc(), "readTimeUtc");
        ClickHouseTimeContract.requireMillisecondPrecision(aggregate.readTimeLocal(), "readTimeLocal");
        ClickHouseTimeContract.requireLocalMatches(
                aggregate.readTimeUtc(), aggregate.readTimeLocal(), aggregate.timeZone(), "readTimeLocal");

        try (Connection connection = connectionProvider.openConnection();
             PreparedStatement statement = connection.prepareStatement(INSERT_MEASUREMENT)) {
            int index = 1;
            statement.setLong(index++, aggregate.clientId());
            statement.setLong(index++, aggregate.locationId());
            statement.setLong(index++, aggregate.groupId());
            statement.setLong(index++, aggregate.measurementId());
            statement.setLong(index++, aggregate.readTimeUtc().toEpochMilli());
            statement.setString(index++, ClickHouseTimeContract.formatLocalForStorage(aggregate.readTimeLocal()));
            statement.setString(index++, aggregate.timeZone().getId());
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(aggregate.value(), "value"));
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(
                    aggregate.consumption(), "consumption"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.valueInterpolatedQualityPercent(), "valueInterpolatedQualityPercent"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.valueIncompleteQualityPercent(), "valueIncompleteQualityPercent"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.consumptionInterpolatedQualityPercent(), "consumptionInterpolatedQualityPercent"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.consumptionIncompleteQualityPercent(), "consumptionIncompleteQualityPercent"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.qualityPercent(), "qualityPercent"));
            statement.setString(index++, metadata.commandId());
            statement.setString(index++, metadata.calculationRunId());
            statement.setLong(index++, metadata.calculationVersion());
            statement.setLong(index++, metadata.createdAt().toEpochMilli());
            statement.setLong(index, metadata.updatedAt().toEpochMilli());
            statement.executeUpdate();
        }
    }

    public void writeRollup(
            MeasurementRollupAggregate aggregate,
            AggregateWriteMetadata metadata
    ) throws SQLException {
        Objects.requireNonNull(aggregate, "aggregate is required");
        Objects.requireNonNull(metadata, "metadata is required");
        validateMeasurementIdentity(aggregate.clientId(), aggregate.locationId(), aggregate.groupId(), aggregate.measurementId());
        validateRollupTimes(aggregate);
        requireUInt32(aggregate.valuesCount(), "valuesCount");
        requireUInt32(aggregate.expected15mPoints(), "expected15mPoints");

        String sql = "INSERT INTO " + tableFor(aggregate) + System.lineSeparator() + ROLLUP_COLUMNS;
        try (Connection connection = connectionProvider.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            statement.setLong(index++, aggregate.clientId());
            statement.setLong(index++, aggregate.locationId());
            statement.setLong(index++, aggregate.groupId());
            statement.setLong(index++, aggregate.measurementId());
            statement.setLong(index++, aggregate.bucketStartUtc().toEpochMilli());
            statement.setLong(index++, aggregate.bucketEndUtc().toEpochMilli());
            statement.setString(index++, ClickHouseTimeContract.formatLocalForStorage(aggregate.bucketStartLocal()));
            statement.setString(index++, ClickHouseTimeContract.formatLocalForStorage(aggregate.bucketEndLocal()));
            statement.setString(index++, aggregate.timeZone().getId());
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(aggregate.value(), "value"));
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(
                    aggregate.consumption(), "consumption"));
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(
                    aggregate.minConsumptionByReadTime(), "minConsumptionByReadTime"));
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(
                    aggregate.minConsumption(), "minConsumption"));
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(
                    aggregate.maxConsumption(), "maxConsumption"));
            setNullableDecimal(statement, index++, ClickHouseDecimalContract.nullableMetering(
                    aggregate.avgConsumption(), "avgConsumption"));
            statement.setLong(index++, aggregate.valuesCount());
            statement.setLong(index++, aggregate.expected15mPoints());
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualitySum(
                    aggregate.valueIncompleteQualitySum(), "valueIncompleteQualitySum"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualitySum(
                    aggregate.valueInterpolatedQualitySum(), "valueInterpolatedQualitySum"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualitySum(
                    aggregate.consumptionIncompleteQualitySum(), "consumptionIncompleteQualitySum"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualitySum(
                    aggregate.consumptionInterpolatedQualitySum(), "consumptionInterpolatedQualitySum"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.valueIncompleteQualityPercent(), "valueIncompleteQualityPercent"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.valueInterpolatedQualityPercent(), "valueInterpolatedQualityPercent"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.consumptionIncompleteQualityPercent(), "consumptionIncompleteQualityPercent"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.consumptionInterpolatedQualityPercent(), "consumptionInterpolatedQualityPercent"));
            statement.setBigDecimal(index++, ClickHouseDecimalContract.qualityPercent(
                    aggregate.qualityPercent(), "qualityPercent"));
            statement.setString(index++, metadata.calculationRunId());
            statement.setLong(index++, metadata.calculationVersion());
            statement.setLong(index++, metadata.createdAt().toEpochMilli());
            statement.setLong(index, metadata.updatedAt().toEpochMilli());
            statement.executeUpdate();
        }
    }

    private static void validateRollupTimes(MeasurementRollupAggregate aggregate) {
        ClickHouseTimeContract.requireMillisecondPrecision(aggregate.bucketStartUtc(), "bucketStartUtc");
        ClickHouseTimeContract.requireMillisecondPrecision(aggregate.bucketEndUtc(), "bucketEndUtc");
        ClickHouseTimeContract.requireMillisecondPrecision(aggregate.bucketStartLocal(), "bucketStartLocal");
        ClickHouseTimeContract.requireMillisecondPrecision(aggregate.bucketEndLocal(), "bucketEndLocal");
        ClickHouseTimeContract.requireLocalMatches(
                aggregate.bucketStartUtc(), aggregate.bucketStartLocal(), aggregate.timeZone(), "bucketStartLocal");
        ClickHouseTimeContract.requireLocalMatches(
                aggregate.bucketEndUtc(), aggregate.bucketEndLocal(), aggregate.timeZone(), "bucketEndLocal");
    }

    private static String tableFor(MeasurementRollupAggregate aggregate) {
        return switch (aggregate.granularity()) {
            case HOURLY -> "measurement_aggregate_hourly_current";
            case DAILY -> "measurement_aggregate_daily_current";
            case MONTHLY -> "measurement_aggregate_monthly_current";
            case YEARLY -> "measurement_aggregate_yearly_current";
        };
    }

    private static void validateMeasurementIdentity(long clientId, long locationId, long groupId, long measurementId) {
        requireUnsigned(clientId, "clientId");
        requireUnsigned(locationId, "locationId");
        requireUnsigned(groupId, "groupId");
        requireUnsigned(measurementId, "measurementId");
    }

    private static void requireCommandId(AggregateWriteMetadata metadata) {
        if (metadata.commandId() == null) {
            throw new IllegalArgumentException("commandId is required for 15-minute aggregate writes");
        }
    }

    private static void requireUnsigned(long value, String field) {
        if (value < 0) {
            throw new IllegalArgumentException(field + " must not be negative");
        }
    }

    private static void requireUInt32(long value, String field) {
        if (value < 0 || value > UINT32_MAX) {
            throw new IllegalArgumentException(field + " does not fit ClickHouse UInt32: " + value);
        }
    }

    private static void setNullableLong(PreparedStatement statement, int index, Long value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.BIGINT);
        } else {
            statement.setLong(index, value);
        }
    }

    private static void setNullableDecimal(PreparedStatement statement, int index, BigDecimal value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.DECIMAL);
        } else {
            statement.setBigDecimal(index, value);
        }
    }
}
