package com.metering.platform.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementRollupAggregate;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClickHouseAggregateDomainContractTest {

    private static final String INPUT_15M_DDL = "input_aggregate_15m_current.sql";
    private static final String MEASUREMENT_15M_DDL = "measurement_aggregate_15m_current.sql";
    private static final List<String> ROLLUP_DDL_FILES = List.of(
            "measurement_aggregate_hourly_current.sql",
            "measurement_aggregate_daily_current.sql",
            "measurement_aggregate_monthly_current.sql",
            "measurement_aggregate_yearly_current.sql");

    @Test
    void containsEveryDomainBackedAggregateField() throws IOException {
        assertDomainFields(
                INPUT_15M_DDL,
                InputAggregate15m.class,
                Map.of("baseValue", "base_value_without_initial"),
                Set.of());
        assertDomainFields(
                MEASUREMENT_15M_DDL,
                MeasurementAggregate15m.class,
                Map.of(),
                Set.of());

        for (String ddlFile : ROLLUP_DDL_FILES) {
            assertDomainFields(
                    ddlFile,
                    MeasurementRollupAggregate.class,
                    Map.of("expected15mPoints", "expected_15m_points"),
                    Set.of("granularity"));
        }
    }

    @Test
    void storesCompleteUtcAndLocalTimeContracts() throws IOException {
        Map<String, String> inputColumns = columns(loadDdl(INPUT_15M_DDL));
        assertDefinition(inputColumns, "read_time_utc", "DateTime64(3, 'UTC')");

        Map<String, String> measurementColumns = columns(loadDdl(MEASUREMENT_15M_DDL));
        assertDefinition(measurementColumns, "read_time_utc", "DateTime64(3, 'UTC')");
        assertDefinition(measurementColumns, "read_time_local", "DateTime64(3)");
        assertDefinition(measurementColumns, "time_zone", "LowCardinality(String)");

        for (String ddlFile : ROLLUP_DDL_FILES) {
            Map<String, String> rollupColumns = columns(loadDdl(ddlFile));
            assertDefinition(rollupColumns, "bucket_start_utc", "DateTime64(3, 'UTC')");
            assertDefinition(rollupColumns, "bucket_end_utc", "DateTime64(3, 'UTC')");
            assertDefinition(rollupColumns, "bucket_start_local", "DateTime64(3)");
            assertDefinition(rollupColumns, "bucket_end_local", "DateTime64(3)");
            assertDefinition(rollupColumns, "time_zone", "LowCardinality(String)");
        }
    }

    @Test
    void preservesNullableConsumptionContracts() throws IOException {
        assertNullableDecimal(columns(loadDdl(MEASUREMENT_15M_DDL)), "consumption");

        for (String ddlFile : ROLLUP_DDL_FILES) {
            Map<String, String> rollupColumns = columns(loadDdl(ddlFile));
            assertNullableDecimal(rollupColumns, "consumption");
            assertNullableDecimal(rollupColumns, "min_consumption_by_read_time");
            assertNullableDecimal(rollupColumns, "min_consumption");
            assertNullableDecimal(rollupColumns, "max_consumption");
            assertNullableDecimal(rollupColumns, "avg_consumption");
        }
    }

    @Test
    void storesMeteringValuesWithoutLosingKnownLegacyPrecision() throws IOException {
        Map<String, String> inputColumns = columns(loadDdl(INPUT_15M_DDL));
        assertDefinition(inputColumns, "base_value_without_initial", "Nullable(Decimal(76, 20))");
        assertDefinition(inputColumns, "initial_value", "Nullable(Decimal(76, 20))");
        assertDefinition(inputColumns, "value", "Nullable(Decimal(76, 20))");

        Map<String, String> measurementColumns = columns(loadDdl(MEASUREMENT_15M_DDL));
        assertDefinition(measurementColumns, "value", "Nullable(Decimal(76, 20))");
        assertDefinition(measurementColumns, "consumption", "Nullable(Decimal(76, 20))");

        for (String ddlFile : ROLLUP_DDL_FILES) {
            Map<String, String> rollupColumns = columns(loadDdl(ddlFile));
            for (String column : List.of(
                    "value",
                    "consumption",
                    "min_consumption_by_read_time",
                    "min_consumption",
                    "max_consumption",
                    "avg_consumption"
            )) {
                assertDefinition(rollupColumns, column, "Nullable(Decimal(76, 20))");
            }
        }
    }

    private void assertDomainFields(
            String ddlFile,
            Class<?> recordType,
            Map<String, String> renamedFields,
            Set<String> representationOnlyFields
    ) throws IOException {
        assertThat(recordType.isRecord()).as("%s must remain a record", recordType.getName()).isTrue();
        Set<String> ddlColumns = columns(loadDdl(ddlFile)).keySet();
        List<String> expectedColumns = Arrays.stream(recordType.getRecordComponents())
                .map(RecordComponent::getName)
                .filter(name -> !representationOnlyFields.contains(name))
                .map(name -> renamedFields.getOrDefault(name, toSnakeCase(name)))
                .toList();

        assertThat(ddlColumns)
                .as("domain-backed columns in %s", ddlFile)
                .containsAll(expectedColumns);
    }

    private void assertDefinition(Map<String, String> columns, String column, String type) {
        assertThat(columns.get(column))
                .as("%s definition", column)
                .isEqualTo(type);
    }

    private void assertNullableDecimal(Map<String, String> columns, String column) {
        assertThat(columns.get(column))
                .as("%s nullable decimal definition", column)
                .startsWith("Nullable(Decimal(");
    }

    private Map<String, String> columns(String ddl) {
        Map<String, String> result = new LinkedHashMap<>();
        ddl.lines()
                .map(String::strip)
                .filter(line -> line.matches("[a-z][a-z0-9_]*\\s+.+"))
                .forEach(line -> {
                    String definition = line.endsWith(",")
                            ? line.substring(0, line.length() - 1)
                            : line;
                    String[] parts = definition.split("\\s+", 2);
                    result.put(parts[0], parts[1]);
                });
        return result;
    }

    private String toSnakeCase(String value) {
        return value.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
    }

    private String loadDdl(String ddlFile) throws IOException {
        String resource = "/clickhouse/ddl/" + ddlFile;
        try (InputStream stream = getClass().getResourceAsStream(resource)) {
            assertThat(stream).as("test resource %s", resource).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
