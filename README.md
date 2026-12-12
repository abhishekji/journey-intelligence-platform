# Journey Intelligence Platform

 Java 21 + Spring Boot, React/TypeScript, ClickHouse, Kafka-compatible Redpanda, Elasticsearch (ELK source), Prometheus.

## Run locally
Prerequisites: JDK 21, Maven 3.9+, Node 20+, Docker Desktop/Engine.

1. `docker compose up -d`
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
