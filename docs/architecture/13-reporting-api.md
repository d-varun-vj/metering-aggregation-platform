# Reporting API

## Architecture

Do not expose reporting from Flink jobs.

Use a separate Reporting Service:

```text
Browser
  -> consuming application / BFF
    -> Aggregator Reporting Service
      -> ClickHouse
```

## Internal protocol

Use gRPC between the consuming application and the Aggregator Reporting Service.

Expose both unary and streaming methods.

The browser-facing application may expose REST/HTTP or another API to the browser.

## Unary gRPC

Use for small/medium reports and dashboards:

```protobuf
rpc GetInputValues(GetInputValuesRequest) returns (GetInputValuesResponse);
rpc GetMeasurementReadings(GetMeasurementReadingsRequest) returns (GetMeasurementReadingsResponse);
rpc GetMeasurementConsumptions(GetMeasurementConsumptionsRequest) returns (GetMeasurementConsumptionsResponse);
rpc GetMeasurementData(GetMeasurementDataRequest) returns (GetMeasurementDataResponse);
rpc GetMeasurementAggregates(GetMeasurementAggregatesRequest) returns (GetMeasurementAggregatesResponse);
```

## Server-streaming gRPC

Use for large time-series payloads:

```protobuf
rpc StreamMeasurementAggregates(GetMeasurementAggregatesRequest)
  returns (stream MeasurementAggregateBatch);
```

The consuming application may buffer and return a complete HTTP response, or stream to the browser via SSE/WebSocket/chunked HTTP.

## Downloadable reports

Reports downloaded as files should use an async export path:

```text
CreateReportExport
  -> export job
  -> read ClickHouse
  -> write CSV/Parquet/XLSX to object storage
  -> return job id / signed URL
```

Expose:

```protobuf
rpc CreateReportExport(CreateReportExportRequest) returns (CreateReportExportResponse);
rpc GetReportExportStatus(GetReportExportStatusRequest) returns (GetReportExportStatusResponse);
rpc StreamReportExport(GetReportExportRequest) returns (stream ReportFileChunk);
```

## Business endpoint distinctions

Preserve current business distinctions:

- Input values
- Measurement readings
- Measurement consumptions
- combined Measurement data
- quarter edges
- continuous aggregate-style responses

## Timestamp presentation

Measurement responses must present `readTime` in Measurement timezone.

Optionally include UTC timestamp for debugging, but the primary business timestamp is local to the Measurement timezone.

## Required response information

- client_id
- location_id
- group_id
- measurement_id
- input_id where applicable
- read_time / bucket_start in Measurement timezone for Measurement APIs
- optional UTC read_time for debugging
- bucket_end where applicable
- time_zone
- value
- consumption
- min_consumption_by_read_time
- min_consumption
- max_consumption
- avg_consumption
- values_count
- Input interpolated flag
- four Measurement quality fields
- quality_percent
- incomplete/interpolated boolean flags
- aggregation_status
- calculation_updated_at
- reprocessing_status if affected

## Filtering rules

Reading APIs:

```text
filter using value incomplete quality
```

Consumption APIs:

```text
filter using consumption incomplete quality
```

Combined data APIs must preserve current distinction between reading completeness and consumption availability.
