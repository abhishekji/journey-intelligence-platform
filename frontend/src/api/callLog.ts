import { useSyncExternalStore } from 'react';

export interface ApiCall {
  id: number;
  at: number;
  method: string;
  url: string;
  status: number | null;
  durationMs: number;
  requestId: string;
  error?: string;
}

const MAX_ENTRIES = 100;
let entries: ApiCall[] = [];
let nextId = 1;
const listeners = new Set<() => void>();

export function recordApiCall(call: Omit<ApiCall, 'id'>): void {
  entries = [{ ...call, id: nextId++ }, ...entries].slice(0, MAX_ENTRIES);
  listeners.forEach((l) => l());
}

export function clearApiCalls(): void {
  entries = [];
  listeners.forEach((l) => l());
}

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function useApiCalls(): ApiCall[] {
  return useSyncExternalStore(subscribe, () => entries);
}
