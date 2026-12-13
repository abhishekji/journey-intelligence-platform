import { useCallback, useEffect, useState } from 'react';
import { AsyncState, useAsync } from './useAsync';
import { useLive } from './useLive';

type Params = Record<string, string | number | undefined>;

interface Snapshot<T> {
  data: T;
  rows: Record<string, number>;
  at: string;
}

/**
 * Data that the server pushes over SSE (`/api/live/stream/{topic}`): the first snapshot arrives on connect and a
 * fresh one whenever new rows are committed, so no REST call is made while Live is on. With Live off, or if the
 * stream cannot be opened (e.g. invalid parameters), it falls back to a single `fetcher` call so errors and manual
 * refresh keep working.
 */
export function useLiveData<T>(topic: string, params: Params, fetcher: () => Promise<T>): AsyncState<T> {
  const { enabled, setStatus } = useLive();
  const query = new URLSearchParams(
    Object.entries(params).filter((e): e is [string, string | number] => e[1] !== undefined && e[1] !== ''
    ).map(([k, v]) => [k, String(v)]),
  ).toString();

  const [failedQuery, setFailedQuery] = useState<string>();
  const streaming = enabled && failedQuery !== `${topic}?${query}`;
  const rest = useAsync(fetcher, [topic, query], !streaming);

  const [data, setData] = useState<T>();
  const [loading, setLoading] = useState(true);
  const [nonce, setNonce] = useState(0);

  useEffect(() => {
    if (!streaming) return;
    setLoading(true);
    const source = new EventSource(`/api/live/stream/${topic}?${query}`);
    source.onopen = () => setStatus({ connected: true });
    source.addEventListener('snapshot', (e) => {
      const snapshot = JSON.parse((e as MessageEvent<string>).data) as Snapshot<T>;
      setData(snapshot.data);
      setLoading(false);
      const hasRows = Object.keys(snapshot.rows ?? {}).length > 0;
      setStatus({
        connected: true,
        lastUpdateAt: new Date(snapshot.at),
        ...(hasRows ? { lastRows: snapshot.rows } : {}),
      });
    });
    source.onerror = () => {
      setStatus({ connected: false });
      // CLOSED means the server refused the subscription (it will not retry); use REST to surface the error.
      if (source.readyState === EventSource.CLOSED) setFailedQuery(`${topic}?${query}`);
    };
    return () => {
      source.close();
      setStatus({ connected: undefined });
    };
  }, [streaming, topic, query, nonce, setStatus]);

  const reload = useCallback(() => {
    setFailedQuery(undefined);
    setNonce((n) => n + 1);
    rest.reload();
  }, [rest]);

  return streaming ? { data, error: undefined, loading, reload } : { ...rest, reload };
}

/** Derives a sub-state (e.g. one chart's data) from a larger live snapshot. */
export function select<T, R>(state: AsyncState<T>, pick: (data: T) => R): AsyncState<R> {
  return { ...state, data: state.data === undefined ? undefined : pick(state.data) };
}
