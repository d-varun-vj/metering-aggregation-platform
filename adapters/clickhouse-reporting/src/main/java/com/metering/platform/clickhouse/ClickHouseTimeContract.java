package com.metering.platform.clickhouse;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

final class ClickHouseTimeContract {

    private static final DateTimeFormatter CLICKHOUSE_LOCAL_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private ClickHouseTimeContract() {
    }

    static void requireMillisecondPrecision(Instant instant, String field) {
        if (instant.getNano() % 1_000_000 != 0) {
            throw new IllegalArgumentException(field + " exceeds DateTime64(3) precision: " + instant);
        }
    }

    static void requireMillisecondPrecision(LocalDateTime value, String field) {
        if (value.getNano() % 1_000_000 != 0) {
            throw new IllegalArgumentException(field + " exceeds DateTime64(3) precision: " + value);
        }
    }

    static void requireLocalMatches(
            Instant instant,
            LocalDateTime storedLocal,
            ZoneId zoneId,
            String field
    ) {
        LocalDateTime expected = LocalDateTime.ofInstant(instant, zoneId);
        if (!expected.equals(storedLocal)) {
            throw new IllegalArgumentException(
                    field + " " + storedLocal + " does not match " + instant + " in " + zoneId);
        }
    }

    static String formatLocalForStorage(LocalDateTime value) {
        return CLICKHOUSE_LOCAL_FORMAT.format(value);
    }

    static LocalDateTime parseLocalFromStorage(String value, String field) {
        try {
            return LocalDateTime.parse(value, CLICKHOUSE_LOCAL_FORMAT);
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException(field + " is not a ClickHouse DateTime64(3): " + value, exception);
        }
    }

    static String formatLocalForResponse(LocalDateTime value) {
        return DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(value);
    }
}
