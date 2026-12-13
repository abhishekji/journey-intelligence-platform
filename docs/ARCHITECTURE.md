# Architecture

```text
React portal + product tracking SDK
   | REST events / dashboard queries
Spring Boot API + source adapters
   |-- Journey data: event endpoint / CSV backfill
   |-- Adobe: Reporting API or Data Feeds / CSV backfill
   |-- ELK: Elasticsearch search_after / log shipper
   |
Kafka topics -> bounded consumers -> normalize / validate / deduplicate
   -> ClickHouse facts and aggregates -> Spring analytics APIs -> React charts
```

## Data model
`journey_events` is event grain; `adobe_daily` is aggregate grain; `elk_logs` is curated technical log grain; `ingestion_audit` records imports. Keep raw payloads out of ClickHouse unless there is a specific approved need. Store only allow-listed dimensions and measures. IDs are for joins/drill-down, not Prometheus labels.

## ETL
Use bounded streaming parsers and batches, stable event IDs, idempotent writes, retries, DLQ and durable checkpoints. For Elasticsearch historical extraction use PIT + `search_after`; for Adobe use report API/Data Feeds with pagination and report-suite definitions. Use overlapping sync windows for late arrivals. Archive immutable source files in S3 for replay. A click is not a completed business transaction. Derive abandonment only after an agreed inactivity window.

## ClickHouse
MergeTree is append-friendly; monthly partitioning supports retention and pruning. ORDER BY keys reflect common filter paths. At scale, add replicated/sharded tables, Distributed tables, materialized views, projections, S3 tiering, query limits and pre-aggregations. Exact distinct counts are costly at high cardinality; use approximate aggregates only where business accepts them.

## Reactive note
The backend uses Spring MVC (blocking JDBC on servlet threads); If non-blocking external HTTP calls (e.g. Adobe) are added later, use WebClient from the `sync` module and keep JDBC batch writes on bounded worker threads, never on a Netty event loop. Scale ingestion with independent Kafka consumers and backpressure.

## Why a modular monolith, and the path to microservices
Ingestion, analytics and observability share one ClickHouse store and one small team-sized codebase, so separate services would add network hops, deployment and tracing overhead without benefit yet. Module boundaries are enforced by packages (modules only depend on `common`), so a split is mechanical when needed. Likely first extraction: `ingestion` as a Kafka-consuming worker (different scaling and failure profile from the read-heavy `analytics` API), then `analytics` + `observability` stay as the query API. Requirements before splitting: propagate `X-Request-Id`/trace context between services (the filter already honours inbound ids), per-service metrics (already tagged by `application`), and a gateway for routing.

## Cross-source correlation (before storage)
Both ingestion paths (CSV/JSONL upload via `BatchIngester.enrich`, live Kafka batches via `LiveEventConsumer`) call `correlation/RecordCorrelator` just before the ClickHouse insert:
- **Journey events** (master data): `journey_type`, `event_type`, `channel`, `device`, `status` are canonicalised (`Dimensions`); a missing `trace_id` is filled from the ELK log with the same `request_id`.
- **ELK logs**: resolved to a journey by `journey_id`, else `trace_id`, else `request_id`, and they inherit the journey's `journey_type`/`channel`/`device`. `correlation_status` = DIRECT | TRACE | REQUEST | NONE.
- **Adobe rows**: same canonical dimensions, so they join with journey events on day + `journey_type`.
- Links are kept in a bounded in-memory index; misses are looked up in ClickHouse once per batch, so arrival order across sources and batches does not matter. Lookup failures never fail ingestion (the record is stored with status NONE).
- Read side: `GET /api/analytics/reconciliation` (journey starts/completions vs Adobe, with gaps) and `GET /api/analytics/correlation` (log link coverage, errors per journey type). Metric: `journey.correlation{source,outcome}`.
- Logs that arrive before their journey stay NONE (they are still joinable at read time via `trace_id`, see the trace view).
- Existing ClickHouse volumes: run the four `ALTER TABLE journey.elk_logs ADD COLUMN IF NOT EXISTS ...` statements at the end of `clickhouse/init.sql` once.
