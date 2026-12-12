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
The backend uses Spring MVC (blocking JDBC on servlet threads); WebFlux was removed because nothing used it. If non-blocking external HTTP calls (e.g. Adobe) are added later, use WebClient from the `sync` module and keep JDBC batch writes on bounded worker threads, never on a Netty event loop. Scale ingestion with independent Kafka consumers and backpressure.

## Why a modular monolith, and the path to microservices
Ingestion, analytics and observability share one ClickHouse store and one small team-sized codebase, so separate services would add network hops, deployment and tracing overhead without benefit yet. Module boundaries are enforced by packages (modules only depend on `common`), so a split is mechanical when needed. Likely first extraction: `ingestion` as a Kafka-consuming worker (different scaling and failure profile from the read-heavy `analytics` API), then `analytics` + `observability` stay as the query API. Requirements before splitting: propagate `X-Request-Id`/trace context between services (the filter already honours inbound ids), per-service metrics (already tagged by `application`), and a gateway for routing.
