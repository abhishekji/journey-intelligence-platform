import { FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { observabilityApi } from '../api/endpoints';
import { AsyncView } from '../components/AsyncView';
import { Card } from '../components/Card';
import { DataTable } from '../components/DataTable';
import { PageHeader } from '../components/PageHeader';
import { StatusBadge } from '../components/StatusBadge';
import { useLiveData } from '../hooks/useLiveData';
import type { LogFilters } from '../types/api';
import { formatDateTime } from '../utils/format';

const FIELDS: { key: keyof LogFilters; label: string }[] = [
  { key: 'service', label: 'Service' },
  { key: 'level', label: 'Level' },
  { key: 'journeyId', label: 'Journey id' },
  { key: 'traceId', label: 'Trace id' },
  { key: 'requestId', label: 'Request id' },
];

/** Filters live in the URL so a filtered log view can be bookmarked or shared. */
export default function LogsPage() {
  const [params, setParams] = useSearchParams();
  const filters: LogFilters = { limit: 100 };
  FIELDS.forEach(({ key }) => {
    const v = params.get(key);
    if (v) (filters as Record<string, unknown>)[key] = v;
  });

  const logs = useLiveData('logs', { ...filters }, () => observabilityApi.logs(filters));

  const apply = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const data = new FormData(e.currentTarget);
    const next = new URLSearchParams();
    FIELDS.forEach(({ key }) => {
      const v = String(data.get(key) ?? '').trim();
      if (v) next.set(key, v);
    });
    setParams(next);
  };

  return (
    <>
      <PageHeader eyebrow="DEBUG" title="Log explorer" description="Search the ELK-sourced technical logs." onRefresh={logs.reload} />
      <form className="filters" onSubmit={apply} key={params.toString()}>
        {FIELDS.map(({ key, label }) => (
          <label key={key}>
            {label}
            <input name={key} defaultValue={params.get(key) ?? ''} />
          </label>
        ))}
        <button type="submit">Search</button>
        <button type="button" className="secondary" onClick={() => setParams({})}>
          Clear
        </button>
      </form>
      <Card title="Results" subtitle="Newest first, limited to 100 rows">
        <AsyncView state={logs}>
          {(rows) => (
            <DataTable
              rows={rows}
              rowKey={(r) => r.logId}
              empty="No logs match these filters."
              columns={[
                { header: 'Time', render: (r) => formatDateTime(r.logTime) },
                { header: 'Level', render: (r) => <StatusBadge value={r.level} /> },
                { header: 'Service', render: (r) => r.service },
                { header: 'Endpoint', render: (r) => `${r.method} ${r.endpoint}` },
                { header: 'HTTP', render: (r) => r.statusCode },
                { header: 'ms', render: (r) => r.durationMs },
                { header: 'Error', render: (r) => r.errorCode || '—' },
                { header: 'Journey', render: (r) => r.journeyId },
                { header: 'Message', render: (r) => r.message },
              ]}
            />
          )}
        </AsyncView>
      </Card>
    </>
  );
}
