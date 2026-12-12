export interface Summary {
  started: number;
  completed: number;
  failed: number;
  revenue: number;
  uploadFailures: number;
  conversionRate: number;
}

export interface DailyPoint {
  day: string;
  started: number;
  completed: number;
  failures: number;
}

export interface FunnelStep {
  step: string;
  journeys: number;
  events: number;
}

export interface TechnicalOverview {
  errorsByService: { service: string; errors: number; p95Ms: number }[];
  statusCodes: { statusCode: number; count: number }[];
  topErrorCodes: { errorCode: string; count: number }[];
}

export interface DateRange {
  from: string;
  to: string;
}

export interface IngestionResult {
  source: string;
  rowsRead: number;
  rowsWritten: number;
  rowsRejected: number;
  sampleErrors: string[];
}

export interface AuditEntry {
  ingestionId: string;
  source: string;
  fileName: string;
  startedAt: string;
  finishedAt: string;
  rowsRead: number;
  rowsWritten: number;
  rowsRejected: number;
  status: 'SUCCESS' | 'PARTIAL' | 'FAILED';
  details: string;
}

export interface SystemStatus {
  application: string;
  startedAt: string;
  uptimeSeconds: number;
  dependencies: { name: string; up: boolean; latencyMs: number; error: string | null }[];
  kafkaPublishEnabled: boolean;
  tables: { table: string; rows: number; latest: string | null }[];
}

export interface LogEntry {
  logId: string;
  logTime: string;
  journeyId: string;
  traceId: string;
  requestId: string;
  service: string;
  level: string;
  endpoint: string;
  method: string;
  statusCode: number;
  durationMs: number;
  errorCode: string;
  message: string;
}

export interface LogFilters {
  service?: string;
  level?: string;
  journeyId?: string;
  traceId?: string;
  requestId?: string;
  limit?: number;
}

export interface JourneyEventView {
  eventTime: string;
  eventType: string;
  stepId: string;
  stepSequence: number;
  status: string;
  durationMs: number;
  errorCode: string;
  traceId: string;
  requestId: string;
  amount: number;
}

export interface JourneyTrace {
  journeyId: string;
  events: JourneyEventView[];
  logs: LogEntry[];
}

export interface FailedJourney {
  journeyId: string;
  journeyType: string;
  failedAt: string;
  lastStep: string;
  errorCode: string;
}

export interface ActuatorHealth {
  status: string;
  components?: Record<string, { status: string; details?: Record<string, unknown> }>;
}
