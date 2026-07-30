package com.metering.platform.clickhouse;

public record InputStorageDimensions(
        Long physicalLocationId,
        Long physicalGroupId,
        Long deviceId,
        Long subdeviceId
) {
    public InputStorageDimensions {
        requireUnsigned(physicalLocationId, "physicalLocationId");
        requireUnsigned(physicalGroupId, "physicalGroupId");
        requireUnsigned(deviceId, "deviceId");
        requireUnsigned(subdeviceId, "subdeviceId");
    }

    public static InputStorageDimensions empty() {
        return new InputStorageDimensions(null, null, null, null);
    }

    private static void requireUnsigned(Long value, String field) {
        if (value != null && value < 0) {
            throw new IllegalArgumentException(field + " must not be negative");
        }
    }
}
