import { FormEvent, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { observabilityApi } from '../api/endpoints';
import { AsyncView } from '../components/AsyncView';
import { Card } from '../components/Card';
import { DataTable } from '../components/DataTable';
import { PageHeader } from '../components/PageHeader';
import { StatusBadge } from '../components/StatusBadge';
import { useLiveData } from '../hooks/useLiveData';
import { formatDateTime } from '../utils/format';

export default function JourneysPage() {
  const { journeyId } = useParams();
  const navigate = useNavigate();
  const [query, setQuery] = useState(journeyId ?? '');
  const failed = useLiveData('failures', { limit: 20 }, () => observabilityApi.failedJourneys(20));

  const search = (e: FormEvent) => {
    e.preventDefault();
    if (query.trim()) navigate(`/journeys/${encodeURIComponent(query.trim())}`);
  };

  return (
    <>
      <PageHeader
        eyebrow="DEBUG"
        title="Journey explorer"
        description="Find a failed journey and see its business events next to the technical logs correlated by journey and trace id."
        onRefresh={failed.reload}
      />
      <form className="filters" onSubmit={search}>
        <label>
          Journey id
          <input value={query} placeholder="JRN-000186" onChange={(e) => setQuery(e.target.value)} />
        </label>
        <button type="submit">Trace</button>
      </form>

      {journeyId ? (
        <TracePanel journeyId={journeyId} />
      ) : (
        <Card title="Recent failures" subtitle="Journeys with a failed journey or upload event; click one to trace it">
          <AsyncView state={failed}>
            {(rows) => (
              <DataTable
                rows={rows}
                rowKey={(r) => r.journeyId}
                onRowClick={(r) => navigate(`/journeys/${encodeURIComponent(r.journeyId)}`)}
                empty="No failed journeys. Import sample data first."
                columns={[
                  { header: 'Journey', render: (r) => r.journeyId },
                  { header: 'Type', render: (r) => r.journeyType },
                  { header: 'Last step', render: (r) => r.lastStep },
                  { header: 'Error', render: (r) => r.errorCode || '—' },
                  { header: 'When', render: (r) => formatDateTime(r.failedAt) },
                ]}
              />
            )}
          </AsyncView>
        </Card>
      )}
    </>
  );
}

function TracePanel({ journeyId }: { journeyId: string }) {
  const trace = useLiveData('trace', { journeyId }, () => observabilityApi.trace(journeyId));
  return (
    <AsyncView state={trace}>
      {(t) => (
        <>
          <Card title={`Business events — ${t.journeyId}`} subtitle={`${t.events.length} events`}>
            <DataTable
              rows={t.events}
              rowKey={(r) => `${r.eventTime}-${r.stepSequence}-${r.eventType}-${r.requestId}`}
              empty="No events for this journey id."
              columns={[
                { header: 'Time', render: (r) => formatDateTime(r.eventTime) },
                { header: 'Event', render: (r) => r.eventType },
                { header: 'Step', render: (r) => `${r.stepSequence}. ${r.stepId}` },
                { header: 'Status', render: (r) => <StatusBadge value={r.status} /> },
                { header: 'ms', render: (r) => r.durationMs },
                { header: 'Error', render: (r) => r.errorCode || '—' },
                {
                  header: 'Request',
                  render: (r) => (r.requestId ? <Link to={`/logs?requestId=${r.requestId}`}>{r.requestId}</Link> : '—'),
                },
              ]}
            />
          </Card>
          <Card title="Correlated technical logs" subtitle={`${t.logs.length} log lines`}>
            <DataTable
              rows={t.logs}
              rowKey={(r) => r.logId}
              empty="No logs correlated with this journey."
              columns={[
                { header: 'Time', render: (r) => formatDateTime(r.logTime) },
                { header: 'Level', render: (r) => <StatusBadge value={r.level} /> },
                { header: 'Service', render: (r) => r.service },
                { header: 'Endpoint', render: (r) => `${r.method} ${r.endpoint}` },
                { header: 'HTTP', render: (r) => r.statusCode },
                { header: 'ms', render: (r) => r.durationMs },
                { header: 'Error', render: (r) => r.errorCode || '—' },
                { header: 'Message', render: (r) => r.message },
              ]}
            />
          </Card>
        </>
      )}
    </AsyncView>
  );
}
