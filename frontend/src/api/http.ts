import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';
import { recordApiCall } from './callLog';

/** Error shape every API failure is normalised to, so the UI can always show a requestId. */
export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number | null,
    readonly requestId: string | null,
    readonly title?: string,
  ) {
    super(message);
  }
}

interface Timed extends InternalAxiosRequestConfig {
  meta?: { start: number; requestId: string };
}

function newRequestId(): string {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `ui-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

export const http = axios.create({ baseURL: '/api', timeout: 60_000 });

http.interceptors.request.use((config: Timed) => {
  const requestId = newRequestId();
  config.headers.set('X-Request-Id', requestId);
  config.meta = { start: performance.now(), requestId };
  return config;
});

function log(config: Timed | undefined, status: number | null, error?: string): void {
  if (!config?.meta) return;
  recordApiCall({
    at: Date.now(),
    method: (config.method ?? 'get').toUpperCase(),
    url: `${config.baseURL ?? ''}${config.url ?? ''}`,
    status,
    durationMs: Math.round(performance.now() - config.meta.start),
    requestId: config.meta.requestId,
    error,
  });
}

http.interceptors.response.use(
  (response) => {
    log(response.config as Timed, response.status);
    return response;
  },
  (error: AxiosError<{ detail?: string; title?: string; requestId?: string }>) => {
    const config = error.config as Timed | undefined;
    const body = error.response?.data;
    const status = error.response?.status ?? null;
    const requestId = body?.requestId ?? (error.response?.headers?.['x-request-id'] as string | undefined) ?? config?.meta?.requestId ?? null;
    const message =
      body?.detail ??
      (status === null ? 'The API is unreachable. Is the backend running on port 8080?' : error.message);
    log(config, status, message);
    return Promise.reject(new ApiError(message, status, requestId, body?.title));
  },
);

export function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : String(error);
}
