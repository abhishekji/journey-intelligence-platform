CREATE DATABASE IF NOT EXISTS journey;
CREATE TABLE IF NOT EXISTS journey.journey_events (
 event_id UUID, journey_id String, customer_ref String, session_id String,
 journey_type LowCardinality(String), event_type LowCardinality(String),
 step_id LowCardinality(String), step_sequence UInt16, event_time DateTime64(3,'UTC'),
 channel LowCardinality(String), device LowCardinality(String), status LowCardinality(String),
 trace_id String, request_id String, amount Decimal(18,2) DEFAULT 0,
 currency LowCardinality(String) DEFAULT 'INR', file_size_bytes UInt64 DEFAULT 0,
 duration_ms UInt32 DEFAULT 0, error_code LowCardinality(String) DEFAULT '',
 source LowCardinality(String) DEFAULT 'JOURNEY'
) ENGINE=MergeTree PARTITION BY toYYYYMM(event_time)
ORDER BY (journey_type,event_time,journey_id,event_id) TTL event_time + INTERVAL 24 MONTH DELETE;

CREATE TABLE IF NOT EXISTS journey.adobe_daily (
 report_date Date, report_suite LowCardinality(String), journey_type LowCardinality(String),
 channel LowCardinality(String), device LowCardinality(String), visits UInt64,
 unique_visitors UInt64, journey_starts UInt64, completions UInt64, orders UInt64,
 revenue Decimal(18,2), source_row_id String
) ENGINE=MergeTree PARTITION BY toYYYYMM(report_date)
ORDER BY (report_suite,report_date,journey_type,channel,device);

CREATE TABLE IF NOT EXISTS journey.elk_logs (
 log_id UUID, log_time DateTime64(3,'UTC'), journey_id String, trace_id String,
 request_id String, service LowCardinality(String), environment LowCardinality(String),
 level LowCardinality(String), endpoint String, method LowCardinality(String),
 status_code UInt16, duration_ms UInt32, error_code LowCardinality(String), message String
) ENGINE=MergeTree PARTITION BY toYYYYMM(log_time)
ORDER BY (service,log_time,journey_id,log_id) TTL log_time + INTERVAL 90 DAY DELETE;

CREATE TABLE IF NOT EXISTS journey.ingestion_audit (
 ingestion_id UUID, source LowCardinality(String), file_name String,
 started_at DateTime64(3,'UTC'), finished_at DateTime64(3,'UTC'),
 rows_read UInt64, rows_written UInt64, rows_rejected UInt64,
 status LowCardinality(String), details String
) ENGINE=MergeTree PARTITION BY toYYYYMM(started_at)
ORDER BY (source,started_at,ingestion_id);
