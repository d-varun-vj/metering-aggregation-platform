package com.metering.platform.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ReportingDecimalContractTest {

    @Test
    void representsEveryBusinessDecimalAsTextInsteadOfBinaryFloatingPoint() throws IOException {
        String proto = loadProto();

        assertThat(proto).doesNotContain("double ", "float ");
        assertThat(proto).contains(
                "string value_interpolated_quality_percent = 1;",
                "string value_incomplete_quality_percent = 2;",
                "string value = 4;",
                "optional string value = 4;",
                "optional string consumption = 5;",
                "optional string min_consumption_by_read_time = 7;",
                "optional string avg_consumption = 10;");
    }

    private String loadProto() throws IOException {
        String resource = "/proto/reporting_service.proto";
        try (InputStream stream = getClass().getResourceAsStream(resource)) {
            assertThat(stream).as("test resource %s", resource).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
