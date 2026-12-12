import type { ReactNode } from 'react';
import type { AsyncState } from '../hooks/useAsync';
import { ErrorNotice } from './ErrorNotice';

/** Standard loading / error / content handling for any useAsync result. */
export function AsyncView<T>({ state, children }: { state: AsyncState<T>; children: (data: T) => ReactNode }) {
  if (state.error) return <ErrorNotice error={state.error} onRetry={state.reload} />;
  if (state.data === undefined) return <p className="muted">{state.loading ? 'Loading…' : 'No data'}</p>;
  return <div className={state.loading ? 'refreshing' : undefined}>{children(state.data)}</div>;
}
