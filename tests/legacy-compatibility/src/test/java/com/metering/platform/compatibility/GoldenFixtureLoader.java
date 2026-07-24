package com.metering.platform.compatibility;

import com.metering.platform.domain.AggregationGranularity;
import com.metering.platform.domain.CanonicalInputReading;
import com.metering.platform.domain.InputAggregate15m;
import com.metering.platform.domain.InputMetadata;
import com.metering.platform.domain.MeasurementAggregate15m;
import com.metering.platform.domain.MeasurementInputDependency;
import com.metering.platform.domain.MeasurementKind;
import com.metering.platform.domain.MeasurementMetadata;
import com.metering.platform.domain.MeasurementRollupAggregate;
import com.metering.platform.domain.MetricBehaviour;
import com.metering.platform.domain.Sign;
import com.metering.platform.domain.SourceType;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.function.Function;

final class GoldenFixtureLoader {
    static final String NULL = "\\N";
    private static final DateTimeFormatter LEGACY_DATABASE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter LEGACY_DATABASE_OFFSET_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssx");

    GoldenScenario load(String scenarioName) {
        String root = "golden/" + scenarioName + "/";
        Properties properties = loadProperties(root + "fixture.properties");
        String scenarioId = required(properties, "scenarioId");
        if (!scenarioName.equals(scenarioId)) {
            throw new IllegalArgumentException("Scenario directory and scenarioId differ: " + scenarioName + " != " + scenarioId);
        }
        Instant fromInclusive = Instant.parse(required(properties, "fromInclusive"));
        Instant toInclusive = Instant.parse(required(properties, "toInclusive"));
        Instant inputFromInclusive = optional(properties, "inputFromInclusive")
                .map(Instant::parse)
                .orElse(fromInclusive);
        Instant inputToInclusive = optional(properties, "inputToInclusive")
                .map(Instant::parse)
                .orElse(toInclusive);

        List<InputMetadata> inputMetadata = loadTsv(root + "input-metadata.tsv", this::inputMetadata);
        List<CanonicalInputReading> readings = loadTsv(root + "canonical-readings.tsv", this::canonicalReading);
        List<InputAggregate15m> expectedInputs = loadTsv(root + "expected-input-15m.tsv", this::inputAggregate);
        java.util.Optional<String> legacyInputReadingsFile = optional(properties, "legacyInputReadingsFile");
        if (readings.isEmpty() && legacyInputReadingsFile.isPresent()) {
            InputMetadata metadata = exactlyOneInputMetadata(scenarioId, inputMetadata);
            readings = loadRequiredCsv(
                    root + legacyInputReadingsFile.get(), row -> legacyCanonicalReading(row, metadata)
            );
        }
        java.util.Optional<String> legacyInputAggregatesFile = optional(properties, "legacyInputAggregatesFile");
        if (expectedInputs.isEmpty() && legacyInputAggregatesFile.isPresent()) {
            InputMetadata metadata = exactlyOneInputMetadata(scenarioId, inputMetadata);
            expectedInputs = loadRequiredCsv(
                    root + legacyInputAggregatesFile.get(), row -> legacyInputAggregate(row, metadata)
            );
        }
        List<MeasurementMetadata> measurements = loadTsv(root + "measurement-metadata.tsv", this::measurementMetadata);
        if (measurements.size() > 1) {
            throw new IllegalArgumentException(scenarioId + " contains more than one Measurement metadata row");
        }
        List<MeasurementInputDependency> dependencies = loadTsv(
                root + "measurement-dependencies.tsv", this::dependency
        );
        List<MeasurementAggregate15m> expectedMeasurements = loadTsv(
                root + "expected-measurement-15m.tsv", this::measurementAggregate
        );
        java.util.Optional<String> legacyDependenciesFile = optional(
                properties, "legacyMeasurementDependenciesFile"
        );
        if (dependencies.isEmpty() && legacyDependenciesFile.isPresent()) {
            MeasurementMetadata metadata = exactlyOneMeasurementMetadata(scenarioId, measurements);
            dependencies = loadRequiredCsv(
                    root + legacyDependenciesFile.get(), row -> legacyDependency(row, metadata)
            );
        }
        java.util.Optional<String> legacyMeasurementsFile = optional(
                properties, "legacyMeasurementAggregatesFile"
        );
        if (expectedMeasurements.isEmpty() && legacyMeasurementsFile.isPresent()) {
            MeasurementMetadata metadata = exactlyOneMeasurementMetadata(scenarioId, measurements);
            expectedMeasurements = loadRequiredCsv(
                    root + legacyMeasurementsFile.get(), row -> legacyMeasurementAggregate(row, metadata)
            );
        }

        return new GoldenScenario(
                scenarioId,
                required(properties, "description"),
                ProvenanceType.valueOf(required(properties, "provenanceType")),
                required(properties, "legacySourceReference"),
                required(properties, "legacyMethodReferences"),
                fromInclusive,
                toInclusive,
                inputFromInclusive,
                inputToInclusive,
                optional(properties, "measurementTimeZone").map(ZoneId::of).orElse(null),
                required(properties, "verifiedBy"),
                LocalDate.parse(required(properties, "verificationDate")),
                required(properties, "notes"),
                List.copyOf(inputMetadata),
                List.copyOf(readings),
                List.copyOf(expectedInputs),
                measurements.isEmpty() ? null : measurements.get(0),
                List.copyOf(dependencies),
                List.copyOf(expectedMeasurements),
                List.copyOf(loadTsv(root + "expected-rollups.tsv", this::rollup))
        );
    }

    private Properties loadProperties(String resource) {
        try (InputStream input = requiredResource(resource)) {
            Properties properties = new Properties();
            properties.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            return properties;
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load " + resource, exception);
        }
    }

    private <T> List<T> loadTsv(String resource, Function<Map<String, String>, T> mapper) {
        return loadDelimited(resource, "\\t", "TSV", mapper);
    }

    private <T> List<T> loadRequiredCsv(String resource, Function<Map<String, String>, T> mapper) {
        List<T> rows = loadDelimited(resource, ",", "CSV", mapper);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Required legacy database export is missing or empty: " + resource);
        }
        return rows;
    }

    private <T> List<T> loadDelimited(
            String resource,
            String delimiter,
            String format,
            Function<Map<String, String>, T> mapper
    ) {
        InputStream input = getClass().getClassLoader().getResourceAsStream(resource);
        if (input == null) {
            return List.of();
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            List<String> lines = reader.lines()
                    .filter(line -> !line.isBlank())
                    .filter(line -> !line.startsWith("#"))
                    .toList();
            if (lines.isEmpty()) {
                return List.of();
            }
            List<String> headers = cells(lines.get(0), delimiter);
            List<T> result = new ArrayList<>();
            for (int lineIndex = 1; lineIndex < lines.size(); lineIndex++) {
                List<String> cells = cells(lines.get(lineIndex), delimiter);
                if (cells.size() != headers.size()) {
                    throw new IllegalArgumentException(resource + ":" + (lineIndex + 1)
                            + " has " + cells.size() + " " + format + " columns; expected " + headers.size());
                }
                Map<String, String> row = new LinkedHashMap<>();
                for (int column = 0; column < headers.size(); column++) {
                    row.put(headers.get(column), cells.get(column));
                }
                result.add(mapper.apply(row));
            }
            return result;
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load " + resource, exception);
        }
    }

    private static List<String> cells(String line, String delimiter) {
        if (!",".equals(delimiter)) {
            return Arrays.asList(line.split(delimiter, -1));
        }
        List<String> result = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < line.length(); index++) {
            char character = line.charAt(index);
            if (character == '"') {
                if (quoted && index + 1 < line.length() && line.charAt(index + 1) == '"') {
                    cell.append('"');
                    index++;
                } else {
                    quoted = !quoted;
                }
            } else if (character == ',' && !quoted) {
                result.add(cell.toString());
                cell.setLength(0);
            } else {
                cell.append(character);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("Unclosed quoted CSV cell");
        }
        result.add(cell.toString());
        return result;
    }

    private InputMetadata inputMetadata(Map<String, String> row) {
        return new InputMetadata(
                longValue(row, "clientId"), nullableLong(row, "physicalLocationId"),
                nullableLong(row, "physicalGroupId"), nullableLong(row, "deviceId"),
                nullableLong(row, "subdeviceId"), longValue(row, "inputId"), value(row, "unit"),
                MetricBehaviour.valueOf(value(row, "behaviour")), longValue(row, "expectedIntervalSeconds"),
                decimal(row, "initialValue"), decimal(row, "multiplicand"),
                instant(row, "startDateInclusiveUtc"), instant(row, "endDateInclusiveUtc"),
                booleanValue(row, "active")
        );
    }

    private CanonicalInputReading canonicalReading(Map<String, String> row) {
        long clientId = longValue(row, "clientId");
        long inputId = longValue(row, "inputId");
        Instant readTime = instantRequired(row, "readTimeUtc");
        return new CanonicalInputReading(
                "golden-" + clientId + "-" + inputId + "-" + readTime,
                "golden-idem-" + clientId + "-" + inputId + "-" + readTime,
                clientId, null, null, null, null, inputId, readTime, readTime,
                decimalRequired(row, "value"), value(row, "unit"), SourceType.LEGACY_BACKFILL,
                "legacy", "legacy", "legacy-" + readTime, "UPSERT"
        );
    }

    private CanonicalInputReading legacyCanonicalReading(Map<String, String> row, InputMetadata metadata) {
        long inputId = longValue(row, "input_id");
        requireInputId(metadata, inputId);
        Instant readTime = legacyDatabaseInstant(row, "read_time");
        String sourceId = value(row, "id");
        return new CanonicalInputReading(
                "legacy-db-" + sourceId,
                "legacy-db-idem-" + sourceId,
                metadata.clientId(), metadata.physicalLocationId(), metadata.physicalGroupId(),
                metadata.deviceId(), metadata.subdeviceId(), inputId, readTime, readTime,
                decimalRequired(row, "value"), metadata.unit(), SourceType.LEGACY_BACKFILL,
                "legacy-database", "legacy-database", sourceId, "UPSERT"
        );
    }

    private InputAggregate15m inputAggregate(Map<String, String> row) {
        return new InputAggregate15m(
                longValue(row, "clientId"), longValue(row, "inputId"), instantRequired(row, "readTimeUtc"),
                decimal(row, "baseValue"), decimal(row, "initialValue"), decimalRequired(row, "value"),
                booleanValue(row, "interpolated")
        );
    }

    private InputAggregate15m legacyInputAggregate(Map<String, String> row, InputMetadata metadata) {
        long inputId = longValue(row, "input_id");
        requireInputId(metadata, inputId);
        BigDecimal baseValue = decimalRequired(row, "value");
        return new InputAggregate15m(
                metadata.clientId(), inputId, legacyDatabaseInstant(row, "read_time"),
                baseValue, metadata.initialValue(), baseValue.add(metadata.initialValue()),
                legacyBoolean(row, "interpolated")
        );
    }

    private MeasurementMetadata measurementMetadata(Map<String, String> row) {
        return new MeasurementMetadata(
                longValue(row, "clientId"), longValue(row, "locationId"), longValue(row, "groupId"),
                longValue(row, "measurementId"), MeasurementKind.valueOf(value(row, "kind")),
                MetricBehaviour.valueOf(value(row, "behaviour")), ZoneId.of(value(row, "timeZone")),
                instant(row, "startDateInclusiveUtc"), instant(row, "endDateInclusiveUtc"),
                booleanValue(row, "active")
        );
    }

    private MeasurementInputDependency dependency(Map<String, String> row) {
        return new MeasurementInputDependency(
                longValue(row, "inputId"), Sign.valueOf(value(row, "sign")),
                decimalRequired(row, "factor"), booleanValue(row, "required")
        );
    }

    private MeasurementInputDependency legacyDependency(
            Map<String, String> row,
            MeasurementMetadata metadata
    ) {
        requireMeasurementId(metadata, longValue(row, "measurement_id"));
        return new MeasurementInputDependency(
                longValue(row, "input_id"), Sign.valueOf(value(row, "sign")),
                decimalRequired(row, "factor"), true
        );
    }

    private MeasurementAggregate15m measurementAggregate(Map<String, String> row) {
        return new MeasurementAggregate15m(
                longValue(row, "clientId"), longValue(row, "locationId"), longValue(row, "groupId"),
                longValue(row, "measurementId"), instantRequired(row, "readTimeUtc"),
                LocalDateTime.parse(value(row, "readTimeLocal")), ZoneId.of(value(row, "timeZone")),
                decimal(row, "value"), decimal(row, "consumption"),
                decimal(row, "valueInterpolatedQualityPercent"), decimal(row, "valueIncompleteQualityPercent"),
                decimal(row, "consumptionInterpolatedQualityPercent"), decimal(row, "consumptionIncompleteQualityPercent"),
                decimal(row, "qualityPercent")
        );
    }

    private MeasurementAggregate15m legacyMeasurementAggregate(
            Map<String, String> row,
            MeasurementMetadata metadata
    ) {
        requireMeasurementId(metadata, longValue(row, "measurement_id"));
        Instant readTime = legacyDatabaseOffsetInstant(row, "read_time");
        BigDecimal valueInterpolated = legacyQualityPercent(row, "interpolated_quality");
        BigDecimal valueIncomplete = legacyQualityPercent(row, "incomplete_quality");
        BigDecimal consumptionInterpolated = legacyQualityPercent(row, "consumption_interpolated_quality");
        BigDecimal consumptionIncomplete = legacyQualityPercent(row, "consumption_incomplete_quality");
        BigDecimal quality = List.of(
                        valueInterpolated,
                        valueIncomplete,
                        consumptionInterpolated,
                        consumptionIncomplete
                ).stream()
                .min(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        return new MeasurementAggregate15m(
                metadata.clientId(), metadata.locationId(), metadata.groupId(), metadata.measurementId(),
                readTime, LocalDateTime.ofInstant(readTime, metadata.timeZone()), metadata.timeZone(),
                decimal(row, "value"), decimal(row, "consumption"),
                valueInterpolated, valueIncomplete, consumptionInterpolated, consumptionIncomplete, quality
        );
    }

    private MeasurementRollupAggregate rollup(Map<String, String> row) {
        return new MeasurementRollupAggregate(
                longValue(row, "clientId"), longValue(row, "locationId"), longValue(row, "groupId"),
                longValue(row, "measurementId"), AggregationGranularity.valueOf(value(row, "granularity")),
                instantRequired(row, "bucketStartUtc"), instantRequired(row, "bucketEndUtc"),
                LocalDateTime.parse(value(row, "bucketStartLocal")), LocalDateTime.parse(value(row, "bucketEndLocal")),
                ZoneId.of(value(row, "timeZone")), decimal(row, "value"), decimal(row, "consumption"),
                decimal(row, "minConsumptionByReadTime"), decimal(row, "minConsumption"),
                decimal(row, "maxConsumption"), decimal(row, "avgConsumption"),
                longValue(row, "valuesCount"), longValue(row, "expected15mPoints"),
                decimalRequired(row, "valueIncompleteQualitySum"), decimalRequired(row, "valueInterpolatedQualitySum"),
                decimalRequired(row, "consumptionIncompleteQualitySum"), decimalRequired(row, "consumptionInterpolatedQualitySum"),
                decimalRequired(row, "valueIncompleteQualityPercent"), decimalRequired(row, "valueInterpolatedQualityPercent"),
                decimalRequired(row, "consumptionIncompleteQualityPercent"), decimalRequired(row, "consumptionInterpolatedQualityPercent"),
                decimalRequired(row, "qualityPercent")
        );
    }

    private InputStream requiredResource(String resource) {
        return Objects.requireNonNull(
                getClass().getClassLoader().getResourceAsStream(resource),
                "Missing required fixture resource " + resource
        );
    }

    private static InputMetadata exactlyOneInputMetadata(String scenarioId, List<InputMetadata> inputMetadata) {
        if (inputMetadata.size() != 1) {
            throw new IllegalArgumentException(
                    scenarioId + " legacy Input database export requires exactly one Input metadata row"
            );
        }
        return inputMetadata.get(0);
    }

    private static MeasurementMetadata exactlyOneMeasurementMetadata(
            String scenarioId,
            List<MeasurementMetadata> measurements
    ) {
        if (measurements.size() != 1) {
            throw new IllegalArgumentException(
                    scenarioId + " legacy Measurement database export requires exactly one Measurement metadata row"
            );
        }
        return measurements.get(0);
    }

    private static void requireInputId(InputMetadata metadata, long inputId) {
        if (metadata.inputId() != inputId) {
            throw new IllegalArgumentException(
                    "Legacy database export Input " + inputId + " differs from metadata Input " + metadata.inputId()
            );
        }
    }

    private static void requireMeasurementId(MeasurementMetadata metadata, long measurementId) {
        if (metadata.measurementId() != measurementId) {
            throw new IllegalArgumentException(
                    "Legacy database export Measurement " + measurementId
                            + " differs from metadata Measurement " + metadata.measurementId()
            );
        }
    }

    private static String required(Properties properties, String key) {
        String result = properties.getProperty(key);
        if (result == null || result.isBlank()) {
            throw new IllegalArgumentException("Missing required fixture property " + key);
        }
        return result.trim();
    }

    private static java.util.Optional<String> optional(Properties properties, String key) {
        String result = properties.getProperty(key);
        return result == null || result.isBlank() || NULL.equals(result) || "NULL".equals(result)
                ? java.util.Optional.empty()
                : java.util.Optional.of(result.trim());
    }

    private static String value(Map<String, String> row, String column) {
        String result = row.get(column);
        if (result == null || result.isBlank() || NULL.equals(result)) {
            throw new IllegalArgumentException("Missing required TSV value for " + column);
        }
        return result;
    }

    private static long longValue(Map<String, String> row, String column) {
        return Long.parseLong(value(row, column));
    }

    private static Long nullableLong(Map<String, String> row, String column) {
        String result = row.get(column);
        return result == null || NULL.equals(result) ? null : Long.valueOf(result);
    }

    private static boolean booleanValue(Map<String, String> row, String column) {
        return Boolean.parseBoolean(value(row, column));
    }

    private static boolean legacyBoolean(Map<String, String> row, String column) {
        return switch (value(row, column)) {
            case "t" -> true;
            case "f" -> false;
            default -> throw new IllegalArgumentException("Unsupported legacy boolean for " + column);
        };
    }

    private static BigDecimal decimalRequired(Map<String, String> row, String column) {
        return new BigDecimal(value(row, column));
    }

    private static BigDecimal decimal(Map<String, String> row, String column) {
        String result = row.get(column);
        return result == null || NULL.equals(result) ? null : new BigDecimal(result);
    }

    private static BigDecimal legacyQualityPercent(Map<String, String> row, String column) {
        return decimalRequired(row, column).multiply(new BigDecimal("100"));
    }

    private static Instant instantRequired(Map<String, String> row, String column) {
        return Instant.parse(value(row, column));
    }

    private static Instant instant(Map<String, String> row, String column) {
        String result = row.get(column);
        return result == null || NULL.equals(result) ? null : Instant.parse(result);
    }

    private static Instant legacyDatabaseInstant(Map<String, String> row, String column) {
        return LocalDateTime.parse(value(row, column), LEGACY_DATABASE_TIME).toInstant(ZoneOffset.UTC);
    }

    private static Instant legacyDatabaseOffsetInstant(Map<String, String> row, String column) {
        return OffsetDateTime.parse(value(row, column), LEGACY_DATABASE_OFFSET_TIME).toInstant();
    }
}
