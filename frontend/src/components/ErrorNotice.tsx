import { ApiError } from '../api/http';

export function ErrorNotice({ error, onRetry }: { error: Error; onRetry?: () => void }) {
  const api = error instanceof ApiError ? error : undefined;
  return (
    <div className="notice error" role="alert">
      <strong>{api?.title ?? 'Something went wrong'}</strong>
      <span>{error.message}</span>
      {api && (
        <small>
          {api.status !== null && <>HTTP {api.status} · </>}
          {api.requestId && (
            <>
              requestId <code>{api.requestId}</code> (search it in the backend log)
            </>
          )}
        </small>
      )}
      {onRetry && <button onClick={onRetry}>Retry</button>}
    </div>
  );
}
