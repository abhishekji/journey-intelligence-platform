import { useState } from 'react';
import { actuatorApi, observabilityApi } from '../api/endpoints';
import { errorMessage } from '../api/http';
import { AsyncView } from '../components/AsyncView';
import { Card } from '../components/Card';
import { DataTable } from '../components/DataTable';
import { PageHeader } from '../components/PageHeader';
import { StatusBadge } from '../components/StatusBadge';
import { useAsync } from '../hooks/useAsync';
import { useLiveData } from '../hooks/useLiveData';
import { formatDateTime, formatDuration, formatNumber } from '../utils/format';

const LOGGER = 'com.acme.journey';
const LEVELS = ['TRACE', 'DEBUG', 'INFO', 'WARN', 'ERROR'];

export default function SystemPage() {
  const status = useLiveData('system', {}, () => observabilityApi.status());
  const health = useAsync(() => actuatorApi.health(), []);
  const metrics = useAsync(async () => {
    const [heap, cpu, http] = await Promise.all([
      actuatorApi.metric('jvm.memory.used?tag=area:heap'),
      actuatorApi.metric('process.cpu.usage'),
      actuatorApi.metric('http.server.requests'),
    ]);
    return { heapMb: heap.VALUE / 1_048_576, cpu: cpu.VALUE * 100, requests: http.COUNT, totalSec: http.TOTAL_TIME };
  }, []);
  const refresh = () => [status, health, metrics].forEach((s) => s.reload());

  return (
    <>
      <PageHeader
        eyebrow="MONITORING"
        title="System"
        description="Backend health, data freshness and runtime diagnostics."
        onRefresh={refresh}
      />
      <section className="grid-2">
        <Card title="Application">
          <AsyncView state={status}>
            {(s) => (
              <>
                <p>
                  <strong>{s.application}</strong> — up {formatDuration(s.uptimeSeconds)} (since {formatDateTime(s.startedAt)})
                </p>
                <p>Kafka publishing: <StatusBadge value={s.kafkaPublishEnabled ? 'UP' : 'DISABLED'} /></p>
                {s.dependencies.map((d) => (
                  <p key={d.name}>
                    {d.name}: <StatusBadge value={d.up ? 'UP' : 'DOWN'} /> {d.latencyMs} ms {d.error && <small>{d.error}</small>}
                  </p>
                ))}
              </>
            )}
          </AsyncView>
        </Card>
        <Card title="Actuator health" subtitle="/actuator/health">
          <AsyncView state={health}>
            {(h) => (
              <>
                <p>
                  Overall: <StatusBadge value={h.status} />
                </p>
                {Object.entries(h.components ?? {}).map(([name, c]) => (
                  <p key={name}>
                    {name}: <StatusBadge value={c.status} />
                  </p>
                ))}
              </>
            )}
          </AsyncView>
        </Card>
      </section>

      <Card title="Data freshness" subtitle="Row counts and newest record per table; stale data usually means an import or sync problem">
        <AsyncView state={status}>
          {(s) => (
            <DataTable
              rows={s.tables}
              rowKey={(r) => r.table}
              empty="ClickHouse is unavailable."
              columns={[
                { header: 'Table', render: (r) => r.table },
                { header: 'Rows', render: (r) => formatNumber(r.rows) },
                { header: 'Latest record', render: (r) => formatDateTime(r.latest) },
              ]}
            />
          )}
        </AsyncView>
      </Card>

      <section className="grid-2">
        <Card title="Runtime metrics" subtitle="From /actuator/metrics (full set at /actuator/prometheus)">
          <AsyncView state={metrics}>
            {(m) => (
              <>
                <p>JVM heap used: <strong>{m.heapMb.toFixed(0)} MB</strong></p>
                <p>Process CPU: <strong>{m.cpu.toFixed(1)}%</strong></p>
                <p>HTTP requests served: <strong>{formatNumber(m.requests)}</strong> (avg {m.requests ? ((m.totalSec / m.requests) * 1000).toFixed(1) : 0} ms)</p>
              </>
            )}
          </AsyncView>
        </Card>
        <Card title="Runtime log level" subtitle={`Change ${LOGGER} verbosity without a restart`}>
          <LogLevelControl />
          <p className="links">
            <a href="/swagger-ui.html" target="_blank" rel="noreferrer">Swagger UI</a>
            <a href="http://localhost:9090" target="_blank" rel="noreferrer">Prometheus</a>
          </p>
        </Card>
      </section>
    </>
  );
}

function LogLevelControl() {
  const level = useAsync(() => actuatorApi.getLogLevel(LOGGER), []);
  const [message, setMessage] = useState('');

  async function change(next: string) {
    try {
      await actuatorApi.setLogLevel(LOGGER, next);
      setMessage(`${LOGGER} set to ${next}`);
      level.reload();
    } catch (e) {
      setMessage(errorMessage(e));
    }
  }

  return (
    <AsyncView state={level}>
      {(l) => (
        <>
          <p>
            Effective level: <StatusBadge value={l.effectiveLevel} />
          </p>
          <div className="tags">
            {LEVELS.map((x) => (
              <button key={x} className={x === l.effectiveLevel ? '' : 'secondary'} onClick={() => change(x)}>
                {x}
              </button>
            ))}
          </div>
          {message && <small>{message}</small>}
        </>
      )}
    </AsyncView>
  );
}
