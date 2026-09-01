package com.metering.platform.clickhouse;

import com.metering.aggregation.reporting.v1.GetInputValuesRequest;
import com.metering.aggregation.reporting.v1.GetInputValuesResponse;
import com.metering.aggregation.reporting.v1.GetMeasurementAggregatesRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementAggregatesResponse;
import com.metering.aggregation.reporting.v1.GetMeasurementConsumptionsRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementConsumptionsResponse;
import com.metering.aggregation.reporting.v1.GetMeasurementDataRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementDataResponse;
import com.metering.aggregation.reporting.v1.GetMeasurementQuarterEdgesRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementQuarterEdgesResponse;
import com.metering.aggregation.reporting.v1.GetMeasurementReadingsRequest;
import com.metering.aggregation.reporting.v1.GetMeasurementReadingsResponse;
import com.metering.aggregation.reporting.v1.InputSeries;
import com.metering.aggregation.reporting.v1.InputValuePoint;
import com.metering.aggregation.reporting.v1.MeasurementAggregatePoint;
import com.metering.aggregation.reporting.v1.MeasurementAggregateSeries;
import com.metering.aggregation.reporting.v1.MeasurementQuarterEdgeRequest;
import com.metering.aggregation.reporting.v1.MeasurementQuarterEdges;
import com.metering.aggregation.reporting.v1.MeasurementPoint;
import com.metering.aggregation.reporting.v1.MeasurementSeries;
import com.metering.aggregation.reporting.v1.QualityFields;
import com.metering.aggregation.reporting.v1.TimeRange;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

public final class ClickHouseReportingBoundary {

    private static final String COMPLETE_QUALITY = "CAST('100.0000000000', 'Decimal(13, 10)')";

    private final SqlConnectionProvider connectionProvider;

    public ClickHouseReportingBoundary(SqlConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider is required");
    }

    public GetInputValuesResponse getInputValues(GetInputValuesRequest request) throws SQLException {
        Objects.requireNonNull(request, "request is required");
        long clientId = requireClientId(request.getClientId());
        List<Long> inputIds = requireIds(request.getInputIdsList(), "inputIds");
        InstantRange range = requireRange(request.hasRange(), request.getRange());

        String sql = """
                SELECT input_id, read_time_epoch_millis, value, interpolated
                FROM
                (
                    SELECT
                        client_id,
                        input_id,
                        read_time_utc,
                        toUnixTimestamp64Milli(read_time_utc) AS read_time_epoch_millis,
                        value,
                        interpolated,
                        calculation_version,
                        updated_at
                    FROM input_aggregate_15m_current
                    WHERE client_id = ?
                      AND input_id IN (%s)
                      AND read_time_utc >= fromUnixTimestamp64Milli(?)
                      AND read_time_utc <= fromUnixTimestamp64Milli(?)
                    ORDER BY client_id, input_id, read_time_utc, calculation_version DESC, updated_at DESC
                    LIMIT 1 BY client_id, input_id, read_time_utc
                )
                ORDER BY input_id, read_time_epoch_millis
                """.formatted(placeholders(inputIds.size()));

        Map<Long, InputSeries.Builder> series = new LinkedHashMap<>();
        try (Connection connection = connectionProvider.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindScope(statement, clientId, inputIds, range);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    long inputId = result.getLong("input_id");
                    Instant readTime = Instant.ofEpochMilli(result.getLong("read_time_epoch_millis"));
                    BigDecimal value = result.getBigDecimal("value");
                    if (value == null) {
                        throw new SQLException("Current Input aggregate has null value for input "
                                + inputId + " at " + readTime);
                    }

                    InputValuePoint point = InputValuePoint.newBuilder()
                            .setReadTimeUtc(readTime.toString())
                            .setReadTimeLocal(ClickHouseTimeContract.formatLocalForResponse(
                                    LocalDateTime.ofInstant(readTime, ZoneOffset.UTC)))
                            .setTimeZone("UTC")
                            .setValue(ClickHouseDecimalContract.meteringText(value, "value"))
                            .setInterpolated(result.getInt("interpolated") != 0)
                            .build();
                    series.computeIfAbsent(inputId, ignored -> InputSeries.newBuilder().setInputId(inputId))
                            .addValues(point);
                }
            }
        }

        return GetInputValuesResponse.newBuilder()
                .addAllSeries(series.values().stream().map(InputSeries.Builder::build).toList())
                .build();
    }

    public GetMeasurementReadingsResponse getMeasurementReadings(GetMeasurementReadingsRequest request)
            throws SQLException {
        Objects.requireNonNull(request, "request is required");
        return GetMeasurementReadingsResponse.newBuilder()
                .addAllSeries(readMeasurementSeries(
                        requireClientId(request.getClientId()),
                        requireIds(request.getMeasurementIdsList(), "measurementIds"),
                        requireRange(request.hasRange(), request.getRange()),
                        request.getAllowIncomplete(),
                        MeasurementEndpoint.READING))
                .build();
    }

    public GetMeasurementConsumptionsResponse getMeasurementConsumptions(
            GetMeasurementConsumptionsRequest request
    ) throws SQLException {
        Objects.requireNonNull(request, "request is required");
        return GetMeasurementConsumptionsResponse.newBuilder()
                .addAllSeries(readMeasurementSeries(
                        requireClientId(request.getClientId()),
                        requireIds(request.getMeasurementIdsList(), "measurementIds"),
                        requireRange(request.hasRange(), request.getRange()),
                        request.getAllowIncomplete(),
                        MeasurementEndpoint.CONSUMPTION))
                .build();
    }

    public GetMeasurementDataResponse getMeasurementData(GetMeasurementDataRequest request) throws SQLException {
        Objects.requireNonNull(request, "request is required");
        return GetMeasurementDataResponse.newBuilder()
                .addAllSeries(readMeasurementSeries(
                        requireClientId(request.getClientId()),
                        requireIds(request.getMeasurementIdsList(), "measurementIds"),
                        requireRange(request.hasRange(), request.getRange()),
                        request.getAllowIncomplete(),
                        MeasurementEndpoint.COMBINED))
                .build();
    }

    public GetMeasurementAggregatesResponse getMeasurementAggregates(
            GetMeasurementAggregatesRequest request
    ) throws SQLException {
        Objects.requireNonNull(request, "request is required");
        long clientId = requireClientId(request.getClientId());
        List<Long> measurementIds = requireIds(request.getMeasurementIdsList(), "measurementIds");
        InstantRange range = requireRange(request.hasRange(), request.getRange());
        ReportingGranularity granularity = ReportingGranularity.parse(request.getGranularity());

        List<AggregateRow> rows = granularity == ReportingGranularity.QUARTER
                ? readQuarterAggregates(clientId, measurementIds, range, request.getAllowIncomplete())
                : readRollupAggregates(clientId, measurementIds, range, request.getAllowIncomplete(), granularity);

        Map<SeriesKey, MeasurementAggregateSeries.Builder> series = new LinkedHashMap<>();
        for (AggregateRow row : rows) {
            SeriesKey key = new SeriesKey(row.measurementId(), row.locationId(), row.groupId());
            series.computeIfAbsent(key, ignored -> MeasurementAggregateSeries.newBuilder()
                            .setMeasurementId(row.measurementId())
                            .setLocationId(row.locationId())
                            .setGroupId(row.groupId()))
                    .addValues(toAggregatePoint(row));
        }

        return GetMeasurementAggregatesResponse.newBuilder()
                .addAllSeries(series.values().stream().map(MeasurementAggregateSeries.Builder::build).toList())
                .build();
    }

    public GetMeasurementQuarterEdgesResponse getMeasurementQuarterEdges(
            GetMeasurementQuarterEdgesRequest request
    ) throws SQLException {
        Objects.requireNonNull(request, "request is required");
        long clientId = requireClientId(request.getClientId());
        InstantRange range = requireRange(request.hasRange(), request.getRange());
        List<MeasurementEdgeRequest> measurements = requireMeasurementEdgeRequests(request.getMeasurementsList());

        Map<Long, MeasurementEdges> edgesByMeasurement = new LinkedHashMap<>();
        for (boolean allowIncomplete : List.of(false, true)) {
            List<Long> measurementIds = measurements.stream()
                    .filter(measurement -> measurement.allowIncomplete() == allowIncomplete)
                    .map(MeasurementEdgeRequest::measurementId)
                    .toList();
            if (measurementIds.isEmpty()) {
                continue;
            }
            for (MeasurementRow row : readMeasurementEdgeRows(clientId, measurementIds, range, allowIncomplete)) {
                edgesByMeasurement.merge(
                        row.measurementId(),
                        new MeasurementEdges(row, row),
                        (edges, next) -> new MeasurementEdges(edges.from(), next.to())
                );
            }
        }

        return GetMeasurementQuarterEdgesResponse.newBuilder()
                .addAllMeasurements(edgesByMeasurement.entrySet().stream()
                        .map(entry -> MeasurementQuarterEdges.newBuilder()
                                .setMeasurementId(entry.getKey())
                                .setFrom(toEdgePoint(entry.getValue().from()))
                                .setTo(toEdgePoint(entry.getValue().to()))
                                .build())
                        .toList())
                .build();
    }

    private List<MeasurementSeries> readMeasurementSeries(
            long clientId,
            List<Long> measurementIds,
            InstantRange range,
            boolean allowIncomplete,
            MeasurementEndpoint endpoint
    ) throws SQLException {
        String currentRows = currentMeasurementRowsQuery(measurementIds.size());
        String filter = allowIncomplete ? "" : " WHERE " + endpoint.completenessColumn + " >= " + COMPLETE_QUALITY;
        String sql = "SELECT * FROM (" + currentRows + ") current_rows" + filter
                + " ORDER BY measurement_id, location_id, group_id, read_time_epoch_millis";

        Map<SeriesKey, MeasurementSeries.Builder> series = new LinkedHashMap<>();
        try (Connection connection = connectionProvider.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindScope(statement, clientId, measurementIds, range);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    MeasurementRow row = measurementRow(result);
                    SeriesKey key = new SeriesKey(row.measurementId(), row.locationId(), row.groupId());
                    series.computeIfAbsent(key, ignored -> MeasurementSeries.newBuilder()
                                    .setMeasurementId(row.measurementId())
                                    .setLocationId(row.locationId())
                                    .setGroupId(row.groupId()))
                            .addValues(toMeasurementPoint(row, endpoint, allowIncomplete));
                }
            }
        }
        return series.values().stream().map(MeasurementSeries.Builder::build).toList();
    }

    private List<AggregateRow> readQuarterAggregates(
            long clientId,
            List<Long> measurementIds,
            InstantRange range,
            boolean allowIncomplete
    ) throws SQLException {
        String filter = allowIncomplete
                ? ""
                : " WHERE consumption_incomplete_quality_percent >= " + COMPLETE_QUALITY;
        String sql = "SELECT * FROM (" + currentMeasurementRowsQuery(measurementIds.size()) + ") current_rows"
                + filter + " ORDER BY measurement_id, location_id, group_id, read_time_epoch_millis";

        List<AggregateRow> rows = new ArrayList<>();
        try (Connection connection = connectionProvider.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindScope(statement, clientId, measurementIds, range);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    MeasurementRow row = measurementRow(result);
                    Instant endUtc = row.readTimeUtc().plusSeconds(15 * 60L);
                    LocalDateTime endLocal = LocalDateTime.ofInstant(endUtc, row.timeZone());
                    rows.add(new AggregateRow(
                            row.locationId(),
                            row.groupId(),
                            row.measurementId(),
                            row.readTimeUtc(),
                            endUtc,
                            row.readTimeLocal(),
                            endLocal,
                            row.timeZone(),
                            row.value(),
                            row.consumption(),
                            row.consumption(),
                            row.consumption(),
                            row.consumption(),
                            row.consumption(),
                            1L,
                            row.quality()));
                }
            }
        }
        return rows;
    }

    private List<MeasurementRow> readMeasurementEdgeRows(
            long clientId,
            List<Long> measurementIds,
            InstantRange range,
            boolean allowIncomplete
    ) throws SQLException {
        String filter = allowIncomplete
                ? ""
                : " WHERE value_incomplete_quality_percent >= " + COMPLETE_QUALITY;
        String sql = "SELECT * FROM (" + currentMeasurementRowsQuery(measurementIds.size()) + ") current_rows"
                + filter + " ORDER BY measurement_id, read_time_epoch_millis";

        List<MeasurementRow> rows = new ArrayList<>();
        try (Connection connection = connectionProvider.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindScope(statement, clientId, measurementIds, range);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    rows.add(measurementRow(result));
                }
            }
        }
        return rows;
    }

    private List<AggregateRow> readRollupAggregates(
            long clientId,
            List<Long> measurementIds,
            InstantRange range,
            boolean allowIncomplete,
            ReportingGranularity granularity
    ) throws SQLException {
        String filter = allowIncomplete
                ? ""
                : " WHERE consumption_incomplete_quality_percent >= " + COMPLETE_QUALITY;
        String sql = "SELECT * FROM (" + currentRollupRowsQuery(granularity.table, measurementIds.size())
                + ") current_rows" + filter
                + " ORDER BY measurement_id, location_id, group_id, bucket_start_epoch_millis";

        List<AggregateRow> rows = new ArrayList<>();
        try (Connection connection = connectionProvider.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            bindScope(statement, clientId, measurementIds, range);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    Instant startUtc = Instant.ofEpochMilli(result.getLong("bucket_start_epoch_millis"));
                    Instant endUtc = Instant.ofEpochMilli(result.getLong("bucket_end_epoch_millis"));
                    ZoneId zoneId = zoneId(result.getString("time_zone"));
                    LocalDateTime startLocal = validatedLocal(
                            startUtc, result.getString("bucket_start_local_text"), zoneId, "bucketStartLocal");
                    LocalDateTime endLocal = validatedLocal(
                            endUtc, result.getString("bucket_end_local_text"), zoneId, "bucketEndLocal");
                    rows.add(new AggregateRow(
                            result.getLong("location_id"),
                            result.getLong("group_id"),
                            result.getLong("measurement_id"),
                            startUtc,
                            endUtc,
                            startLocal,
                            endLocal,
                            zoneId,
                            result.getBigDecimal("value"),
                            result.getBigDecimal("consumption"),
                            result.getBigDecimal("min_consumption_by_read_time"),
                            result.getBigDecimal("min_consumption"),
                            result.getBigDecimal("max_consumption"),
                            result.getBigDecimal("avg_consumption"),
                            result.getLong("values_count"),
                            quality(result)));
                }
            }
        }
        return rows;
    }

    private static MeasurementPoint toMeasurementPoint(
            MeasurementRow row,
            MeasurementEndpoint endpoint,
            boolean allowIncomplete
    ) {
        MeasurementPoint.Builder point = MeasurementPoint.newBuilder()
                .setReadTime(ClickHouseTimeContract.formatLocalForResponse(row.readTimeLocal()))
                .setReadTimeUtc(row.readTimeUtc().toString())
                .setTimeZone(row.timeZone().getId())
                .setQuality(toQualityFields(row.quality()));

        if (endpoint != MeasurementEndpoint.CONSUMPTION && row.value() != null) {
            point.setValue(ClickHouseDecimalContract.meteringText(row.value(), "value"));
        }
        boolean suppressCombinedConsumption = endpoint == MeasurementEndpoint.COMBINED
                && !allowIncomplete
                && row.quality().consumptionIncomplete().compareTo(BigDecimal.ZERO) == 0;
        if (endpoint != MeasurementEndpoint.READING && !suppressCombinedConsumption && row.consumption() != null) {
            point.setConsumption(ClickHouseDecimalContract.meteringText(row.consumption(), "consumption"));
        }
        return point.build();
    }

    private static MeasurementPoint toEdgePoint(MeasurementRow row) {
        MeasurementPoint.Builder point = MeasurementPoint.newBuilder()
                .setReadTime(ClickHouseTimeContract.formatLocalForResponse(row.readTimeLocal()))
                .setReadTimeUtc(row.readTimeUtc().toString())
                .setTimeZone(row.timeZone().getId())
                .setQuality(toQualityFields(row.quality()));
        if (row.value() != null) {
            point.setValue(ClickHouseDecimalContract.meteringText(row.value(), "value"));
        }
        if (row.consumption() != null) {
            point.setConsumption(ClickHouseDecimalContract.meteringText(row.consumption(), "consumption"));
        }
        return point.build();
    }

    private static MeasurementAggregatePoint toAggregatePoint(AggregateRow row) {
        if (row.valuesCount() < 0 || row.valuesCount() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("valuesCount cannot be represented by protobuf uint32: " + row.valuesCount());
        }
        MeasurementAggregatePoint.Builder point = MeasurementAggregatePoint.newBuilder()
                .setBucketStart(ClickHouseTimeContract.formatLocalForResponse(row.bucketStartLocal()))
                .setBucketStartUtc(row.bucketStartUtc().toString())
                .setBucketEnd(ClickHouseTimeContract.formatLocalForResponse(row.bucketEndLocal()))
                .setTimeZone(row.timeZone().getId())
                .setValuesCount((int) row.valuesCount())
                .setQuality(toQualityFields(row.quality()));
        setMetering(point::setValue, row.value(), "value");
        setMetering(point::setConsumption, row.consumption(), "consumption");
        setMetering(point::setMinConsumptionByReadTime,
                row.minConsumptionByReadTime(), "minConsumptionByReadTime");
        setMetering(point::setMinConsumption, row.minConsumption(), "minConsumption");
        setMetering(point::setMaxConsumption, row.maxConsumption(), "maxConsumption");
        setMetering(point::setAvgConsumption, row.avgConsumption(), "avgConsumption");
        return point.build();
    }

    private static void setMetering(StringSetter setter, BigDecimal value, String field) {
        if (value != null) {
            setter.set(ClickHouseDecimalContract.meteringText(value, field));
        }
    }

    private static QualityFields toQualityFields(MeasurementQuality quality) {
        return QualityFields.newBuilder()
                .setValueInterpolatedQualityPercent(ClickHouseDecimalContract.qualityPercentText(
                        quality.valueInterpolated(), "valueInterpolatedQualityPercent"))
                .setValueIncompleteQualityPercent(ClickHouseDecimalContract.qualityPercentText(
                        quality.valueIncomplete(), "valueIncompleteQualityPercent"))
                .setConsumptionInterpolatedQualityPercent(ClickHouseDecimalContract.qualityPercentText(
                        quality.consumptionInterpolated(), "consumptionInterpolatedQualityPercent"))
                .setConsumptionIncompleteQualityPercent(ClickHouseDecimalContract.qualityPercentText(
                        quality.consumptionIncomplete(), "consumptionIncompleteQualityPercent"))
                .setQualityPercent(ClickHouseDecimalContract.qualityPercentText(
                        quality.convenience(), "qualityPercent"))
                .build();
    }

    private static MeasurementRow measurementRow(ResultSet result) throws SQLException {
        Instant utc = Instant.ofEpochMilli(result.getLong("read_time_epoch_millis"));
        ZoneId zone = zoneId(result.getString("time_zone"));
        LocalDateTime local = validatedLocal(
                utc, result.getString("read_time_local_text"), zone, "readTimeLocal");
        return new MeasurementRow(
                result.getLong("location_id"),
                result.getLong("group_id"),
                result.getLong("measurement_id"),
                utc,
                local,
                zone,
                result.getBigDecimal("value"),
                result.getBigDecimal("consumption"),
                quality(result));
    }

    private static MeasurementQuality quality(ResultSet result) throws SQLException {
        return new MeasurementQuality(
                requiredDecimal(result, "value_interpolated_quality_percent"),
                requiredDecimal(result, "value_incomplete_quality_percent"),
                requiredDecimal(result, "consumption_interpolated_quality_percent"),
                requiredDecimal(result, "consumption_incomplete_quality_percent"),
                requiredDecimal(result, "quality_percent"));
    }

    private static BigDecimal requiredDecimal(ResultSet result, String column) throws SQLException {
        BigDecimal value = result.getBigDecimal(column);
        if (value == null) {
            throw new SQLException("Required ClickHouse column is null: " + column);
        }
        return value;
    }

    private static LocalDateTime validatedLocal(
            Instant utc,
            String storedLocalText,
            ZoneId zone,
            String field
    ) throws SQLException {
        try {
            LocalDateTime storedLocal = ClickHouseTimeContract.parseLocalFromStorage(storedLocalText, field);
            ClickHouseTimeContract.requireLocalMatches(utc, storedLocal, zone, field);
            return storedLocal;
        } catch (IllegalArgumentException exception) {
            throw new SQLException("Invalid stored timezone contract for " + field, exception);
        }
    }

    private static ZoneId zoneId(String value) throws SQLException {
        try {
            return ZoneId.of(value);
        } catch (DateTimeException exception) {
            throw new SQLException("Invalid stored IANA timezone: " + value, exception);
        }
    }

    private static String currentMeasurementRowsQuery(int measurementIdCount) {
        return """
                SELECT
                    client_id,
                    location_id,
                    group_id,
                    measurement_id,
                    read_time_utc,
                    toUnixTimestamp64Milli(read_time_utc) AS read_time_epoch_millis,
                    toString(read_time_local) AS read_time_local_text,
                    time_zone,
                    value,
                    consumption,
                    value_interpolated_quality_percent,
                    value_incomplete_quality_percent,
                    consumption_interpolated_quality_percent,
                    consumption_incomplete_quality_percent,
                    quality_percent,
                    calculation_version,
                    updated_at
                FROM measurement_aggregate_15m_current
                WHERE client_id = ?
                  AND measurement_id IN (%s)
                  AND read_time_utc >= fromUnixTimestamp64Milli(?)
                  AND read_time_utc <= fromUnixTimestamp64Milli(?)
                ORDER BY client_id, location_id, group_id, measurement_id, read_time_utc,
                         calculation_version DESC, updated_at DESC
                LIMIT 1 BY client_id, location_id, group_id, measurement_id, read_time_utc
                """.formatted(placeholders(measurementIdCount));
    }

    private static String currentRollupRowsQuery(String table, int measurementIdCount) {
        return """
                SELECT
                    client_id,
                    location_id,
                    group_id,
                    measurement_id,
                    bucket_start_utc,
                    bucket_end_utc,
                    toUnixTimestamp64Milli(bucket_start_utc) AS bucket_start_epoch_millis,
                    toUnixTimestamp64Milli(bucket_end_utc) AS bucket_end_epoch_millis,
                    toString(bucket_start_local) AS bucket_start_local_text,
                    toString(bucket_end_local) AS bucket_end_local_text,
                    time_zone,
                    value,
                    consumption,
                    min_consumption_by_read_time,
                    min_consumption,
                    max_consumption,
                    avg_consumption,
                    values_count,
                    value_interpolated_quality_percent,
                    value_incomplete_quality_percent,
                    consumption_interpolated_quality_percent,
                    consumption_incomplete_quality_percent,
                    quality_percent,
                    calculation_version,
                    updated_at
                FROM %s
                WHERE client_id = ?
                  AND measurement_id IN (%s)
                  AND bucket_start_utc >= fromUnixTimestamp64Milli(?)
                  AND bucket_start_utc <= fromUnixTimestamp64Milli(?)
                ORDER BY client_id, location_id, group_id, measurement_id, bucket_start_utc,
                         calculation_version DESC, updated_at DESC
                LIMIT 1 BY client_id, location_id, group_id, measurement_id, bucket_start_utc
                """.formatted(table, placeholders(measurementIdCount));
    }

    private static int bindScope(
            PreparedStatement statement,
            long clientId,
            List<Long> ids,
            InstantRange range
    ) throws SQLException {
        int index = 1;
        statement.setLong(index++, clientId);
        for (long id : ids) {
            statement.setLong(index++, id);
        }
        statement.setLong(index++, range.fromInclusive().toEpochMilli());
        statement.setLong(index, range.toInclusive().toEpochMilli());
        return index;
    }

    private static String placeholders(int count) {
        return String.join(", ", java.util.Collections.nCopies(count, "?"));
    }

    private static long requireClientId(long clientId) {
        if (clientId <= 0) {
            throw new IllegalArgumentException("clientId must be positive and fit signed Java long");
        }
        return clientId;
    }

    private static List<Long> requireIds(List<Long> ids, String field) {
        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be empty");
        }
        TreeSet<Long> unique = new TreeSet<>();
        for (Long id : ids) {
            if (id == null || id <= 0) {
                throw new IllegalArgumentException(field + " values must be positive and fit signed Java long");
            }
            unique.add(id);
        }
        return List.copyOf(unique);
    }

    private static List<MeasurementEdgeRequest> requireMeasurementEdgeRequests(
            List<MeasurementQuarterEdgeRequest> requests
    ) {
        if (requests == null || requests.isEmpty()) {
            throw new IllegalArgumentException("measurements must not be empty");
        }
        TreeSet<Long> measurementIds = new TreeSet<>();
        List<MeasurementEdgeRequest> normalized = new ArrayList<>();
        for (MeasurementQuarterEdgeRequest request : requests) {
            long measurementId = requireClientId(request.getMeasurementId());
            if (!measurementIds.add(measurementId)) {
                throw new IllegalArgumentException("measurements must not include the same measurement more than once");
            }
            normalized.add(new MeasurementEdgeRequest(measurementId, request.getAllowIncomplete()));
        }
        normalized.sort(java.util.Comparator.comparingLong(MeasurementEdgeRequest::measurementId));
        return List.copyOf(normalized);
    }

    private static InstantRange requireRange(boolean present, TimeRange range) {
        if (!present) {
            throw new IllegalArgumentException("range is required");
        }
        try {
            Instant from = Instant.parse(range.getFromInclusive());
            Instant to = Instant.parse(range.getToInclusive());
            ClickHouseTimeContract.requireMillisecondPrecision(from, "fromInclusive");
            ClickHouseTimeContract.requireMillisecondPrecision(to, "toInclusive");
            if (from.isAfter(to)) {
                throw new IllegalArgumentException("fromInclusive must not be after toInclusive");
            }
            return new InstantRange(from, to);
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("range timestamps must be ISO-8601 UTC Instants", exception);
        }
    }

    private enum MeasurementEndpoint {
        READING("value_incomplete_quality_percent"),
        CONSUMPTION("consumption_incomplete_quality_percent"),
        COMBINED("value_incomplete_quality_percent");

        private final String completenessColumn;

        MeasurementEndpoint(String completenessColumn) {
            this.completenessColumn = completenessColumn;
        }
    }

    private enum ReportingGranularity {
        QUARTER(null),
        HOURLY("measurement_aggregate_hourly_current"),
        DAILY("measurement_aggregate_daily_current"),
        MONTHLY("measurement_aggregate_monthly_current"),
        YEARLY("measurement_aggregate_yearly_current");

        private final String table;

        ReportingGranularity(String table) {
            this.table = table;
        }

        private static ReportingGranularity parse(String value) {
            return switch (value == null ? "" : value.strip().toLowerCase(java.util.Locale.ROOT)) {
                case "15m" -> QUARTER;
                case "hourly" -> HOURLY;
                case "daily" -> DAILY;
                case "monthly" -> MONTHLY;
                case "yearly" -> YEARLY;
                default -> throw new IllegalArgumentException(
                        "granularity must be one of: 15m, hourly, daily, monthly, yearly");
            };
        }
    }

    private record InstantRange(Instant fromInclusive, Instant toInclusive) {
    }

    private record SeriesKey(long measurementId, long locationId, long groupId) {
    }

    private record MeasurementQuality(
            BigDecimal valueInterpolated,
            BigDecimal valueIncomplete,
            BigDecimal consumptionInterpolated,
            BigDecimal consumptionIncomplete,
            BigDecimal convenience
    ) {
    }

    private record MeasurementRow(
            long locationId,
            long groupId,
            long measurementId,
            Instant readTimeUtc,
            LocalDateTime readTimeLocal,
            ZoneId timeZone,
            BigDecimal value,
            BigDecimal consumption,
            MeasurementQuality quality
    ) {
    }

    private record MeasurementEdgeRequest(long measurementId, boolean allowIncomplete) {
    }

    private record MeasurementEdges(MeasurementRow from, MeasurementRow to) {
    }

    private record AggregateRow(
            long locationId,
            long groupId,
            long measurementId,
            Instant bucketStartUtc,
            Instant bucketEndUtc,
            LocalDateTime bucketStartLocal,
            LocalDateTime bucketEndLocal,
            ZoneId timeZone,
            BigDecimal value,
            BigDecimal consumption,
            BigDecimal minConsumptionByReadTime,
            BigDecimal minConsumption,
            BigDecimal maxConsumption,
            BigDecimal avgConsumption,
            long valuesCount,
            MeasurementQuality quality
    ) {
    }

    @FunctionalInterface
    private interface StringSetter {
        void set(String value);
    }
}
