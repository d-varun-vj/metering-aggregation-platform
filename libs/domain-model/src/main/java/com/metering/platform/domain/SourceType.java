package com.metering.platform.domain;

public enum SourceType {
    MQTT,
    WEBSOCKET,
    REST,
    LEGACY_BACKFILL,
    RDS_BACKFILL,
    MANUAL_CORRECTION
}
