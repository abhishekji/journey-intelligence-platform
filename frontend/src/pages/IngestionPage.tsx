import { useState } from 'react';
import { UploadCloud } from 'lucide-react';
import { ingestionApi, IngestionKind } from '../api/endpoints';
import { errorMessage } from '../api/http';
import { AsyncView } from '../components/AsyncView';
import { Card } from '../components/Card';
import { DataTable } from '../components/DataTable';
import { ErrorNotice } from '../components/ErrorNotice';
import { PageHeader } from '../components/PageHeader';
import { StatusBadge } from '../components/StatusBadge';
import { useAsync } from '../hooks/useAsync';
import type { IngestionResult } from '../types/api';
import { formatDateTime, formatNumber } from '../utils/format';

const SOURCES: { label: string; kind: IngestionKind; accept: string }[] = [
  { label: 'Journey events CSV', kind: 'journeys', accept: '.csv' },
  { label: 'Adobe aggregate CSV', kind: 'adobe', accept: '.csv' },
  { label: 'ELK JSONL logs', kind: 'elk', accept: '.jsonl,.ndjson' },
];

export default function IngestionPage() {
  const audit = useAsync(() => ingestionApi.audit(50), []);
  const [busy, setBusy] = useState<IngestionKind>();
  const [result, setResult] = useState<IngestionResult>();
  const [error, setError] = useState<Error>();

  async function upload(kind: IngestionKind, file?: File) {
    if (!file) return;
    setBusy(kind);
    setError(undefined);
    try {
      setResult(await ingestionApi.upload(kind, file));
    } catch (e) {
      setResult(undefined);
      setError(e instanceof Error ? e : new Error(errorMessage(e)));
    } finally {
      setBusy(undefined);
      audit.reload();
    }
  }

  return (
    <>
      <PageHeader
        eyebrow="DATA PIPELINE"
        title="Ingestion"
        description="Each importer streams rows, validates an allow-listed schema and writes ClickHouse batches."
        onRefresh={audit.reload}
      />
      <Card title="Load source data">
        <div className="uploads">
          {SOURCES.map(({ label, kind, accept }) => (
            <label key={kind} className={busy ? 'disabled' : undefined}>
              <UploadCloud /> {busy === kind ? 'Uploading…' : label}
              <input
                type="file"
                accept={accept}
                disabled={busy !== undefined}
                onChange={(e) => {
                  upload(kind, e.target.files?.[0]);
                  e.target.value = '';
                }}
              />
            </label>
          ))}
        </div>
        {error && <ErrorNotice error={error} />}
        {result && (
          <div className={`notice ${result.rowsRejected ? 'warn' : 'ok'}`}>
            <strong>{result.source}</strong>
            <span>
              {formatNumber(result.rowsWritten)} written · {formatNumber(result.rowsRejected)} rejected of{' '}
              {formatNumber(result.rowsRead)} read
            </span>
            {result.sampleErrors.map((e) => (
              <small key={e}>{e}</small>
            ))}
          </div>
        )}
      </Card>
      <Card title="Import history" subtitle="Audit trail stored in ClickHouse">
        <AsyncView state={audit}>
          {(rows) => (
            <DataTable
              rows={rows}
              rowKey={(r) => r.ingestionId}
              empty="No imports yet."
              columns={[
                { header: 'Started', render: (r) => formatDateTime(r.startedAt) },
                { header: 'Source', render: (r) => r.source },
                { header: 'File', render: (r) => r.fileName },
                { header: 'Status', render: (r) => <StatusBadge value={r.status} /> },
                { header: 'Read', render: (r) => formatNumber(r.rowsRead) },
                { header: 'Written', render: (r) => formatNumber(r.rowsWritten) },
                { header: 'Rejected', render: (r) => formatNumber(r.rowsRejected) },
                { header: 'Details', render: (r) => r.details || '—' },
              ]}
            />
          )}
        </AsyncView>
      </Card>
    </>
  );
}
