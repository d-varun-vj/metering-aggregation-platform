package com.metering.platform.compatibility;

enum ProvenanceType {
    LEGACY_EXECUTION_EXPORT,
    LEGACY_DATABASE_EXPORT,
    LEGACY_CODE_VERIFIED,
    SPECIFICATION_ONLY;

    boolean isLegacyVerified() {
        return this != SPECIFICATION_ONLY;
    }
}
