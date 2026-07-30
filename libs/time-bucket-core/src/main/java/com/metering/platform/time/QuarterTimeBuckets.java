package com.metering.platform.time;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class QuarterTimeBuckets {
    public static final long QUARTER_MINUTES = 15L;

    private QuarterTimeBuckets() {
    }

    public static Instant roundDownToQuarter(Instant instant) {
        Objects.requireNonNull(instant, "instant is required");
        long epochSeconds = instant.getEpochSecond();
        long bucketSize = QUARTER_MINUTES * 60;
        long rounded = Math.floorDiv(epochSeconds, bucketSize) * bucketSize;
        return Instant.ofEpochSecond(rounded);
    }

    public static Instant roundUpToQuarter(Instant instant) {
        Objects.requireNonNull(instant, "instant is required");
        Instant down = roundDownToQuarter(instant);
        long epochMinute = Math.floorDiv(instant.getEpochSecond(), 60L);
        return Math.floorMod(epochMinute, QUARTER_MINUTES) == 0
                ? down
                : down.plusSeconds(QUARTER_MINUTES * 60L);
    }

    /**
     * Generates 15-minute timestamps including both from and to.
     * This intentionally preserves the currently confirmed inclusive range behaviour.
     */
    public static List<Instant> inclusiveQuarters(Instant fromInclusive, Instant toInclusive) {
        Objects.requireNonNull(fromInclusive, "fromInclusive is required");
        Objects.requireNonNull(toInclusive, "toInclusive is required");
        if (toInclusive.isBefore(fromInclusive)) {
            throw new IllegalArgumentException("toInclusive must be >= fromInclusive");
        }
        Instant current = roundDownToQuarter(fromInclusive);
        Instant end = roundUpToQuarter(toInclusive);
        List<Instant> result = new ArrayList<>();
        while (!current.isAfter(end)) {
            result.add(current);
            current = current.plusSeconds(QUARTER_MINUTES * 60L);
        }
        return result;
    }
}
