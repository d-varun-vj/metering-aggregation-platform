package com.metering.platform.storage;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.clickhouse.ClickHouseContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class ClickHouseExecutableContractTest {

    private static final String CLICKHOUSE_IMAGE = "clickhouse/clickhouse-server:26.4.4.38";
    private static final String DECIMAL_76_20 =
            "12345678901234567890123456789012345678901234567890123456.12345678901234567890";
    private static final List<String> DDL_FILES = List.of(
            "input_aggregate_15m_current.sql",
            "measurement_aggregate_15m_current.sql",
            "measurement_aggregate_hourly_current.sql",
            "measurement_aggregate_daily_current.sql",
            "measurement_aggregate_monthly_current.sql",
            "measurement_aggregate_yearly_current.sql");

    @Container
    private static final ClickHouseContainer CLICKHOUSE = new ClickHouseContainer(
            DockerImageName.parse(CLICKHOUSE_IMAGE))
            .withDatabaseName("metering_contract")
            .withUsername("contract_user")
            .withPassword("contract_password");

    @BeforeAll
    static void executeEveryDdl() throws Exception {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            for (String ddlFile : DDL_FILES) {
                statement.execute(loadDdl(ddlFile));
            }
        }
    }

    @Test
    void executesAllSixDdlsOnThePinnedClickHouseVersion() throws SQLException {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            assertThat(singleString(statement, "SELECT version()"))
                    .isEqualTo("26.4.4.38");

            String tableNames = String.join(", ", DDL_FILES.stream()
                    .map(file -> "'" + file.substring(0, file.length() - ".sql".length()) + "'")
                    .toList());
            assertThat(singleLong(statement,
                    "SELECT count() FROM system.tables WHERE database = currentDatabase() AND name IN ("
                            + tableNames + ")"))
                    .isEqualTo(6L);
            assertThat(singleString(statement, """
                    SELECT type
                    FROM system.columns
                    WHERE database = currentDatabase()
                      AND table = 'measurement_aggregate_15m_current'
                      AND name = 'value'
                    """))
                    .isEqualTo("Nullable(Decimal(76, 20))");
            assertThat(singleString(statement, """
                    SELECT type
                    FROM system.columns
                    WHERE database = currentDatabase()
                      AND table = 'input_aggregate_15m_current'
                      AND name = 'command_id'
                    """))
                    .isEqualTo("Nullable(String)");
            assertThat(singleString(statement, """
                    SELECT type
                    FROM system.columns
                    WHERE database = currentDatabase()
                      AND table = 'measurement_aggregate_15m_current'
                      AND name = 'command_id'
                    """))
                    .isEqualTo("Nullable(String)");
        }
    }

    @Test
    void acceptsLiveQuarterRowsWithoutOriginatingCommandProvenance() throws SQLException {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO input_aggregate_15m_current
                    (
                        client_id, input_id, read_time_utc, value, interpolated,
                        command_id, calculation_run_id, calculation_version, created_at, updated_at
                    )
                    VALUES
                    (
                        3, 3000,
                        toDateTime64('2025-01-01 00:00:00.000', 3, 'UTC'),
                        CAST('12.00000000000000000000', 'Decimal(76, 20)'), 0,
                        NULL, 'live-input-run', 1,
                        toDateTime64('2025-01-01 00:00:01.000', 3, 'UTC'),
                        toDateTime64('2025-01-01 00:00:01.000', 3, 'UTC')
                    )
                    """);
            assertThat(singleLong(statement, """
                    SELECT count()
                    FROM input_aggregate_15m_current
                    WHERE client_id = 3
                      AND input_id = 3000
                      AND isNull(command_id)
                      AND calculation_run_id = 'live-input-run'
                    """))
                    .isEqualTo(1L);
        }
    }

    @Test
    void roundTripsDecimal76Scale20AndScale10QualityWithoutNumericConversion() throws SQLException {
        String insert = """
                INSERT INTO measurement_aggregate_15m_current
                (
                    client_id, location_id, group_id, measurement_id,
                    read_time_utc, read_time_local, time_zone,
                    value, consumption,
                    value_interpolated_quality_percent, value_incomplete_quality_percent,
                    consumption_interpolated_quality_percent, consumption_incomplete_quality_percent,
                    quality_percent,
                    command_id, calculation_run_id, calculation_version, created_at, updated_at
                )
                VALUES
                (
                    1, 10, 100, 1000,
                    toDateTime64('2025-03-30 00:45:00.000', 3, 'UTC'),
                    toDateTime64('2025-03-30 01:45:00.000', 3),
                    'Europe/Warsaw',
                    CAST('%s', 'Decimal(76, 20)'), NULL,
                    CAST('33.3333333333', 'Decimal(13, 10)'),
                    CAST('66.6666666667', 'Decimal(13, 10)'),
                    CAST('100.0000000000', 'Decimal(13, 10)'),
                    CAST('0.0000000000', 'Decimal(13, 10)'),
                    CAST('0.0000000000', 'Decimal(13, 10)'),
                    'command-1', 'run-1', 1,
                    toDateTime64('2025-03-30 00:45:01.000', 3, 'UTC'),
                    toDateTime64('2025-03-30 00:45:01.000', 3, 'UTC')
                )
                """.formatted(DECIMAL_76_20);

        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.execute(insert);

            try (ResultSet result = statement.executeQuery("""
                    SELECT
                        value,
                        isNull(consumption),
                        value_interpolated_quality_percent,
                        value_incomplete_quality_percent,
                        consumption_interpolated_quality_percent,
                        consumption_incomplete_quality_percent,
                        toUnixTimestamp64Milli(read_time_utc),
                        toString(read_time_local),
                        time_zone
                    FROM measurement_aggregate_15m_current
                    WHERE client_id = 1 AND measurement_id = 1000
                    """)) {
                assertThat(result.next()).isTrue();
                assertThat(result.getBigDecimal(1)).isEqualByComparingTo(new BigDecimal(DECIMAL_76_20));
                assertThat(result.getBigDecimal(1).scale()).isEqualTo(20);
                assertThat(result.getBoolean(2)).isTrue();
                assertDecimal(result, 3, "33.3333333333", 10);
                assertDecimal(result, 4, "66.6666666667", 10);
                assertDecimal(result, 5, "100.0000000000", 10);
                assertDecimal(result, 6, "0.0000000000", 10);
                assertThat(result.getLong(7)).isEqualTo(Instant.parse("2025-03-30T00:45:00Z").toEpochMilli());
                assertThat(result.getString(8)).isEqualTo("2025-03-30 01:45:00.000");
                assertThat(result.getString(9)).isEqualTo("Europe/Warsaw");
                assertThat(result.next()).isFalse();
            }
        }
    }

    @Test
    void preservesNullConsumptionAndRepeatedWarsawHourIdentityByUtcBoundary() throws SQLException {
        String insert = """
                INSERT INTO measurement_aggregate_hourly_current
                (
                    client_id, location_id, group_id, measurement_id,
                    bucket_start_utc, bucket_end_utc, bucket_start_local, bucket_end_local, time_zone,
                    value, consumption, min_consumption_by_read_time, min_consumption,
                    max_consumption, avg_consumption,
                    values_count, expected_15m_points,
                    value_incomplete_quality_sum, value_interpolated_quality_sum,
                    consumption_incomplete_quality_sum, consumption_interpolated_quality_sum,
                    value_incomplete_quality_percent, value_interpolated_quality_percent,
                    consumption_incomplete_quality_percent, consumption_interpolated_quality_percent,
                    quality_percent,
                    calculation_run_id, calculation_version, created_at, updated_at
                )
                VALUES
                (
                    2, 20, 200, 2000,
                    toDateTime64('2025-10-26 00:00:00.000', 3, 'UTC'),
                    toDateTime64('2025-10-26 01:00:00.000', 3, 'UTC'),
                    toDateTime64('2025-10-26 02:00:00.000', 3),
                    toDateTime64('2025-10-26 02:00:00.000', 3),
                    'Europe/Warsaw',
                    CAST('1.00000000000000000000', 'Decimal(76, 20)'),
                    NULL, NULL, NULL, NULL, NULL,
                    4, 4,
                    CAST('133.3333333333', 'Decimal(18, 10)'),
                    CAST('133.3333333333', 'Decimal(18, 10)'),
                    CAST('133.3333333333', 'Decimal(18, 10)'),
                    CAST('133.3333333333', 'Decimal(18, 10)'),
                    CAST('33.3333333333', 'Decimal(13, 10)'),
                    CAST('33.3333333333', 'Decimal(13, 10)'),
                    CAST('33.3333333333', 'Decimal(13, 10)'),
                    CAST('33.3333333333', 'Decimal(13, 10)'),
                    CAST('33.3333333333', 'Decimal(13, 10)'),
                    'run-first-hour', 1,
                    toDateTime64('2025-10-26 02:01:00.000', 3, 'UTC'),
                    toDateTime64('2025-10-26 02:01:00.000', 3, 'UTC')
                ),
                (
                    2, 20, 200, 2000,
                    toDateTime64('2025-10-26 01:00:00.000', 3, 'UTC'),
                    toDateTime64('2025-10-26 02:00:00.000', 3, 'UTC'),
                    toDateTime64('2025-10-26 02:00:00.000', 3),
                    toDateTime64('2025-10-26 03:00:00.000', 3),
                    'Europe/Warsaw',
                    CAST('2.00000000000000000000', 'Decimal(76, 20)'),
                    NULL, NULL, NULL, NULL, NULL,
                    4, 4,
                    CAST('266.6666666667', 'Decimal(18, 10)'),
                    CAST('266.6666666667', 'Decimal(18, 10)'),
                    CAST('266.6666666667', 'Decimal(18, 10)'),
                    CAST('266.6666666667', 'Decimal(18, 10)'),
                    CAST('66.6666666667', 'Decimal(13, 10)'),
                    CAST('66.6666666667', 'Decimal(13, 10)'),
                    CAST('66.6666666667', 'Decimal(13, 10)'),
                    CAST('66.6666666667', 'Decimal(13, 10)'),
                    CAST('66.6666666667', 'Decimal(13, 10)'),
                    'run-second-hour', 1,
                    toDateTime64('2025-10-26 02:02:00.000', 3, 'UTC'),
                    toDateTime64('2025-10-26 02:02:00.000', 3, 'UTC')
                )
                """;

        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.execute(insert);

            try (ResultSet result = statement.executeQuery("""
                    SELECT
                        toUnixTimestamp64Milli(bucket_start_utc),
                        toUnixTimestamp64Milli(bucket_end_utc),
                        toString(bucket_start_local),
                        toString(bucket_end_local),
                        time_zone,
                        isNull(consumption),
                        isNull(min_consumption_by_read_time),
                        isNull(min_consumption),
                        isNull(max_consumption),
                        isNull(avg_consumption),
                        toString(value_incomplete_quality_percent)
                    FROM measurement_aggregate_hourly_current
                    WHERE client_id = 2 AND measurement_id = 2000
                    ORDER BY bucket_start_utc
                    """)) {
                assertWarsawHour(
                        result,
                        "2025-10-26T00:00:00Z",
                        "2025-10-26T01:00:00Z",
                        "2025-10-26 02:00:00.000",
                        "2025-10-26 02:00:00.000",
                        "33.3333333333");
                assertWarsawHour(
                        result,
                        "2025-10-26T01:00:00Z",
                        "2025-10-26T02:00:00Z",
                        "2025-10-26 02:00:00.000",
                        "2025-10-26 03:00:00.000",
                        "66.6666666667");
                assertThat(result.next()).isFalse();
            }
        }
    }

    private static void assertWarsawHour(
            ResultSet result,
            String expectedStartUtc,
            String expectedEndUtc,
            String expectedStartLocal,
            String expectedEndLocal,
            String expectedQuality
    ) throws SQLException {
        assertThat(result.next()).isTrue();
        assertThat(result.getLong(1)).isEqualTo(Instant.parse(expectedStartUtc).toEpochMilli());
        assertThat(result.getLong(2)).isEqualTo(Instant.parse(expectedEndUtc).toEpochMilli());
        assertThat(result.getString(3)).isEqualTo(expectedStartLocal);
        assertThat(result.getString(4)).isEqualTo(expectedEndLocal);
        assertThat(result.getString(5)).isEqualTo("Europe/Warsaw");
        assertThat(result.getBoolean(6)).isTrue();
        assertThat(result.getBoolean(7)).isTrue();
        assertThat(result.getBoolean(8)).isTrue();
        assertThat(result.getBoolean(9)).isTrue();
        assertThat(result.getBoolean(10)).isTrue();
        assertThat(result.getString(11)).isEqualTo(expectedQuality);
    }

    private static void assertDecimal(
            ResultSet result,
            int column,
            String expected,
            int expectedScale
    ) throws SQLException {
        BigDecimal actual = result.getBigDecimal(column);
        assertThat(actual).isEqualByComparingTo(new BigDecimal(expected));
        assertThat(actual.scale()).isEqualTo(expectedScale);
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(
                CLICKHOUSE.getJdbcUrl(),
                CLICKHOUSE.getUsername(),
                CLICKHOUSE.getPassword());
    }

    private static String singleString(Statement statement, String sql) throws SQLException {
        try (ResultSet result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getString(1);
        }
    }

    private static long singleLong(Statement statement, String sql) throws SQLException {
        try (ResultSet result = statement.executeQuery(sql)) {
            assertThat(result.next()).isTrue();
            return result.getLong(1);
        }
    }

    private static String loadDdl(String ddlFile) throws IOException {
        String resource = "/clickhouse/ddl/" + ddlFile;
        try (InputStream stream = ClickHouseExecutableContractTest.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IOException("Missing DDL test resource: " + resource);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
