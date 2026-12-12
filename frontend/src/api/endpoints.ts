import { http } from './http';
import type {
  ActuatorHealth,
  AuditEntry,
  DailyPoint,
  DateRange,
  FailedJourney,
  FunnelStep,
  IngestionResult,
  JourneyTrace,
  LogEntry,
  LogFilters,
  Summary,
  SystemStatus,
  TechnicalOverview,
} from '../types/api';
import axios from 'axios';

export const analyticsApi = {
  summary: (range: DateRange) => http.get<Summary>('/analytics/summary', { params: range }).then((r) => r.data),
  daily: (range: DateRange) => http.get<DailyPoint[]>('/analytics/daily', { params: range }).then((r) => r.data),
  funnel: (range: DateRange) => http.get<FunnelStep[]>('/analytics/funnel', { params: range }).then((r) => r.data),
  technical: (range: DateRange) =>
    http.get<TechnicalOverview>('/analytics/technical', { params: range }).then((r) => r.data),
};

export type IngestionKind = 'journeys' | 'adobe' | 'elk';

export const ingestionApi = {
  upload(kind: IngestionKind, file: File): Promise<IngestionResult> {
    const body = new FormData();
    body.append('file', file);
    return http.post<IngestionResult>(`/ingestion/${kind}`, body).then((r) => r.data);
  },
  audit: (limit = 50) => http.get<AuditEntry[]>('/ingestion/audit', { params: { limit } }).then((r) => r.data),
};

export const observabilityApi = {
  status: () => http.get<SystemStatus>('/observability/status').then((r) => r.data),
  logs: (filters: LogFilters) => http.get<LogEntry[]>('/observability/logs', { params: filters }).then((r) => r.data),
  failedJourneys: (limit = 20) =>
    http.get<FailedJourney[]>('/observability/journeys/failed', { params: { limit } }).then((r) => r.data),
  trace: (journeyId: string) =>
    http.get<JourneyTrace>(`/observability/journeys/${encodeURIComponent(journeyId)}/trace`).then((r) => r.data),
};

// Spring Boot Actuator lives outside /api, so it uses its own client.
const actuator = axios.create({ baseURL: '/actuator', timeout: 15_000 });

export const actuatorApi = {
  // Actuator answers 503 with a body when DOWN; surface that body rather than failing.
  health: () =>
    actuator
      .get<ActuatorHealth>('/health', { validateStatus: (s) => s === 200 || s === 503 })
      .then((r) => r.data),
  metric: (name: string) =>
    actuator
      .get<{ measurements: { statistic: string; value: number }[] }>(`/metrics/${name}`)
      .then((r) => Object.fromEntries(r.data.measurements.map((m) => [m.statistic, m.value]))),
  setLogLevel: (logger: string, level: string | null) =>
    actuator.post(`/loggers/${logger}`, { configuredLevel: level }),
  getLogLevel: (logger: string) =>
    actuator.get<{ configuredLevel: string | null; effectiveLevel: string }>(`/loggers/${logger}`).then((r) => r.data),
};
