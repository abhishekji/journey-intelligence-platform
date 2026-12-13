# Journey Intelligence Platform

 Java 21 + Spring Boot, React/TypeScript, ClickHouse, Kafka-compatible Redpanda, Elasticsearch (ELK source), Prometheus.

## Run with Docker (everything)
Prerequisite: Docker Desktop/Engine.

`docker compose up -d --build` then open http://localhost:5173 (UI, nginx proxies `/api` to the backend) or http://localhost:8080/swagger-ui.html.

## Run locally (apps on host)
Prerequisites: JDK 21, Maven 3.9+, Node 20+, Docker Desktop/Engine.

1. `docker compose up -d clickhouse redpanda elasticsearch prometheus` (Prometheus scrapes `backend:8080`, so it only sees metrics when the backend runs in Docker)
2. Backend: `cd backend && mvn spring-boot:run`
3. Frontend: `cd frontend && npm install && npm run dev`
4. Open React at http://localhost:5173; Swagger at http://localhost:8080/swagger-ui.html.

Import the three included sample files from the **Ingestion** page or:
```
curl -F "file=@sample-data/journey-events.csv" http://localhost:8080/api/ingestion/journeys
curl -F "file=@sample-data/adobe-daily.csv" http://localhost:8080/api/ingestion/adobe
curl -F "file=@sample-data/elk-logs.jsonl" http://localhost:8080/api/ingestion/elk
```
Sample data has 1,000 rows per source across 15 months.

## Real-time ingestion
Historical loads stay batch (CSV/JSONL uploads on the **Ingestion** page, scheduled sync). Changes arriving per second use a streaming path:

```
producer / Logstash / Adobe feed --> POST /api/live/{journeys|logs|adobe}  (or produce straight to Kafka)
   --> Kafka topics rt.journey-events | rt.elk-logs | rt.adobe-metrics   (3 partitions, acks=all)
   --> batch consumers (one ClickHouse insert per poll, sub-second) --> ClickHouse tables
   --> LiveHub: recomputes each distinct subscription once per commit (max 1/s)
   --> SSE /api/live/stream/{dashboard|logs|failures|trace|system} pushes the data itself --> UI renders it
```
- Endpoints accept one JSON object or an array (max 1000), using the same snake_case fields as the CSV/JSONL files. `202` means the records are durable in Kafka; `400` bad body; `503` broker unavailable (retry). Invalid records in an array are rejected individually and reported.
- Rows land in the same tables the dashboards query, so any filter/refresh a minute later includes them. The UI is server-pushed, not polled: with the sidebar **Live** button on (default) each page opens one SSE stream and receives full snapshots (KPIs, trend, funnel, log rows, ...) with no REST calls; turning Live off, or a refused subscription, falls back to a single REST fetch. Snapshots reuse the existing SQL, computed once per distinct filter set and shared by all viewers.
- Delivery is at-least-once. Failed ClickHouse inserts are retried ~40 s, then the batch goes to `<topic>.DLT` for replay. ClickHouse drops re-delivered identical insert blocks (`non_replicated_deduplication_window`, set in `clickhouse/init.sql`; on an **existing** volume run those three `ALTER TABLE ... MODIFY SETTING` statements once).
- Adobe live rows are additive intraday deltas for `report_date` (sum them in queries); Adobe has no per-journey identity.
- ELK: ship logs with Logstash's `kafka` output to `rt.elk-logs` (JSON with the fields of `sample-data/elk-logs.jsonl`) or POST them to `/api/live/logs`.
- Snapshots are triggered by rows committed on the same backend instance; with several backend replicas, fan the commit signal out (e.g. a Kafka/Redis notifier) before scaling out.
- Demo traffic: `LIVE_SIMULATOR_ENABLED=true docker compose up -d --build` (rate via `LIVE_SIMULATOR_RATE`, journeys/second).

```
curl -X POST localhost:8080/api/live/journeys -H 'Content-Type: application/json' \
  -d '{"journey_id":"JRN-LIVE-1","journey_type":"LOAN_APPLICATION","event_type":"JOURNEY_STARTED","step_id":"APPLICATION_START","step_sequence":1}'
curl -X POST localhost:8080/api/live/logs -H 'Content-Type: application/json' \
  -d '{"journey_id":"JRN-LIVE-1","service":"gateway","level":"ERROR","status_code":500,"error_code":"API_TIMEOUT","message":"timeout"}'
```
Live metrics: `journey_live_accepted`, `journey_live_rejected`, `journey_live_written`, `journey_live_poison` (tag `source`).

## Code layout
Backend is a **modular monolith** (`com.acme.journey`), one package per module with its own web → service → repository layers; modules share only `common`:

| Module | Responsibility |
|---|---|
| `ingestion` | `BatchIngester` template + `JourneyIngester` / `AdobeIngester` / `ElkIngester`, audit trail, Kafka publisher (best effort) |
| `analytics` | KPIs, daily trend, funnel, technical overview, period comparison |
| `observability` | System status, data freshness, log search, journey trace, recent failures |
| `sync` | Scheduled source sync seam |
| `common` | ClickHouse config, `CorrelationIdFilter`, RFC 7807 `GlobalExceptionHandler`, `DateRange` |

Frontend (`frontend/src`): `api/` (axios client + typed endpoints), `types/`, `hooks/`, `components/` (shared UI), `pages/` (route-level, lazy loaded). Routes: `/` dashboard, `/journeys[/:id]`, `/logs`, `/ingestion`, `/system`.

## Debugging and monitoring
- **Correlation id**: the UI sends `X-Request-Id` on every call; the backend puts it in every log line (`[app,requestId]`), echoes it in the response header and includes it in every error body. The in-app **API calls** panel (bottom bar) lists each call with status, latency and requestId; error banners show the same id.
- **Journey explorer** (`/journeys`): recent failed journeys, then business events side by side with logs correlated by journey/trace id.
- **Log explorer** (`/logs`): filter by service, level, journey, trace or request id; filters are in the URL.
- **Ingestion history**: every import is audited (rows read/written/rejected, sample rejection reasons).
- **System page**: ClickHouse status and latency, table row counts and freshness, `/actuator/health`, JVM/HTTP metrics, and a runtime log-level switch for `com.acme.journey` (via `/actuator/loggers`).
- **Backend metrics** at `/actuator/prometheus`: `http_server_requests_*`, `journey_ingestion_duration`, `journey_ingestion_rows{source,outcome}`, `journey_kafka_publish{outcome}`, all tagged `application`.
- **Logs**: console plus rolling file `backend/logs/journey-api.log` (set `LOG_DIR` to change).
- **Errors** are `application/problem+json` with `requestId`; ClickHouse outages return 503, bad input 400.
- Set `KAFKA_PUBLISH_ENABLED=false` to import without Kafka.

## Data source semantics
- Journey data is first-party event-level data with journey IDs.
- Adobe data is aggregate analytics; it cannot identify individual journeys unless an approved join key is actually present.
- ELK logs are curated technical records correlated using journeyId, traceId and requestId.
- Prometheus is included for platform metrics; the three business ingestion sources requested are Adobe, Journey data and ELK.
- Demo Adobe connector is a CSV import boundary, not a fake live Adobe integration. Real integration requires Adobe OAuth credentials, report suite and selected metrics/dimensions.
- Daily scheduler is included as a safe orchestration seam. Real source sync adapters require credentials, durable checkpoints and pagination.

## What is demonstrated
Business KPIs, funnel, conversion, starts/completions/failures, revenue events, daily trends, service errors, HTTP status distribution, p95 latency, ingestion UI, date filtering, and year-over-year API comparison.

## Engineering notes
CSV/JSONL parsing is streaming with 500-row JDBC batches and allow-listed fields. ClickHouse uses monthly partitions and MergeTree order keys. Production should add schema registry, DLQ/replay, durable checkpoints, S3 raw archive, ClickHouse replicated/sharded tables, materialized views, query limits and RBAC. Blocking JDBC must not run on WebFlux event-loop threads. This is a local demonstration scaffold, not a production billion-event deployment.

See `docs/ARCHITECTURE.md`, `docs/AWS-DEPLOYMENT.md`, `docs/DEMO-WALKTHROUGH.md`.
