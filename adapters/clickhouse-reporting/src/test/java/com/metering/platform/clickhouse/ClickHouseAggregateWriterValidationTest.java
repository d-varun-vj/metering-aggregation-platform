package com.metering.platform.clickhouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.metering.platform.domain.AggregationGranularity;
import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementRollupAggregate;
import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ClickHouseAggregateWriterValidationTest {

    private static final Instant TIME = Instant.parse("2025-01-01T00:00:00Z");
    private static final ZoneId UTC = ZoneOffset.UTC;

    @Test
    void emptyBatchesAreNoOpsWithoutOpeningAConnection() throws Exception {
        AtomicInteger connections = new AtomicInteger();
        ClickHouseAggregateWriter writer = writerThatMustNotConnect(connections);

        writer.writeInputs(List.of());
        writer.writeMeasurements(List.of());
        writer.writeRollups(List.of());

        assertThat(connections).hasValue(0);
    }

    @Test
    void rejectsNullListsAndElementsBeforeOpeningAConnection() {
        AtomicInteger connections = new AtomicInteger();
        ClickHouseAggregateWriter writer = writerThatMustNotConnect(connections);
        List<InputAggregateWrite> withNull = new ArrayList<>();
        withNull.add(null);

        assertThatThrownBy(() -> writer.writeInputs(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("writes is required");
        assertThatThrownBy(() -> writer.writeInputs(withNull))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("writes[0] is required");
        assertThat(connections).hasValue(0);
    }

    @Test
    void validatesEveryInputBeforeOpeningAConnection() {
        AtomicInteger connections = new AtomicInteger();
        ClickHouseAggregateWriter writer = writerThatMustNotConnect(connections);

        assertThatThrownBy(() -> writer.writeInputs(List.of(
                inputWrite("1.0"),
                inputWrite("1.123456789012345678901"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("value scale 21 exceeds ClickHouse scale 20");
        assertThat(connections).hasValue(0);
    }

    @Test
    void validatesEveryMeasurementAndRollupBeforeOpeningAConnection() {
        AtomicInteger connections = new AtomicInteger();
        ClickHouseAggregateWriter writer = writerThatMustNotConnect(connections);

        assertThatThrownBy(() -> writer.writeMeasurements(List.of(
                measurementWrite("100"),
                measurementWrite("100.00000000001"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("qualityPercent scale 11 exceeds ClickHouse scale 10");
        assertThatThrownBy(() -> writer.writeRollups(List.of(
                rollupWrite("1.0"),
                rollupWrite("1.123456789012345678901"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("avgConsumption scale 21 exceeds ClickHouse scale 20");
        assertThat(connections).hasValue(0);
    }

    @Test
    void identifiesTheTargetTableWithoutIncludingMeteringValuesWhenJdbcBatchingFails() {
        ClickHouseAggregateWriter writer = new ClickHouseAggregateWriter(
                ClickHouseAggregateWriterValidationTest::failingBatchConnection);

        assertThatThrownBy(() -> writer.writeInputs(List.of(inputWrite("987654321.123"))))
                .isInstanceOf(SQLException.class)
                .hasMessage("ClickHouse batch write failed for input_aggregate_15m_current")
                .hasRootCauseMessage("simulated JDBC failure")
                .message()
                .doesNotContain("987654321.123");
    }

    private static ClickHouseAggregateWriter writerThatMustNotConnect(AtomicInteger connections) {
        return new ClickHouseAggregateWriter(() -> {
            connections.incrementAndGet();
            throw new AssertionError("validation must finish before opening a connection");
        });
    }

    private static Connection failingBatchConnection() {
        PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(
                PreparedStatement.class.getClassLoader(),
                new Class<?>[]{PreparedStatement.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("executeBatch")) {
                        throw new SQLException("simulated JDBC failure");
                    }
                    return defaultValue(method.getReturnType());
                });
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class},
                (proxy, method, arguments) -> method.getName().equals("prepareStatement")
                        ? statement
                        : defaultValue(method.getReturnType()));
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive() || type == void.class) {
            return null;
        }
        return Array.get(Array.newInstance(type, 1), 0);
    }

    private static InputAggregateWrite inputWrite(String value) {
        return new InputAggregateWrite(
                new InputAggregate15m(1, 10, TIME, null, BigDecimal.ZERO, new BigDecimal(value), false),
                InputStorageDimensions.empty(),
                metadata());
    }

    private static MeasurementAggregateWrite measurementWrite(String qualityPercent) {
        BigDecimal quality = new BigDecimal(qualityPercent);
        return new MeasurementAggregateWrite(
                new MeasurementAggregate15m(
                        1,
                        10,
                        11,
                        12,
                        TIME,
                        LocalDateTime.ofInstant(TIME, UTC),
                        UTC,
                        BigDecimal.ONE,
                        null,
                        BigDecimal.valueOf(100),
                        BigDecimal.valueOf(100),
                        BigDecimal.valueOf(100),
                        BigDecimal.valueOf(100),
                        quality),
                metadata());
    }

    private static MeasurementRollupWrite rollupWrite(String average) {
        return new MeasurementRollupWrite(
                new MeasurementRollupAggregate(
                        1,
                        10,
                        11,
                        12,
                        AggregationGranularity.HOURLY,
                        TIME,
                        TIME.plusSeconds(3600),
                        LocalDateTime.ofInstant(TIME, UTC),
                        LocalDateTime.ofInstant(TIME.plusSeconds(3600), UTC),
                        UTC,
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        new BigDecimal(average),
                        4,
                        4,
                        BigDecimal.valueOf(400),
                        BigDecimal.valueOf(400),
                        BigDecimal.valueOf(400),
                        BigDecimal.valueOf(400),
                        BigDecimal.valueOf(100),
                        BigDecimal.valueOf(100),
                        BigDecimal.valueOf(100),
                        BigDecimal.valueOf(100),
                        BigDecimal.valueOf(100)),
                metadata());
    }

    private static AggregateWriteMetadata metadata() {
        return new AggregateWriteMetadata(null, "run", 1, TIME, TIME);
    }
}
