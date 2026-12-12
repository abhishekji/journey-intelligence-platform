import { AlertTriangle, CheckCircle, TrendingUp, UploadCloud, Users } from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { analyticsApi } from '../api/endpoints';
import { AsyncView } from '../components/AsyncView';
import { Card } from '../components/Card';
import { DataTable } from '../components/DataTable';
import { DateRangeFilter } from '../components/DateRangeFilter';
import { KpiCard } from '../components/KpiCard';
import { PageHeader } from '../components/PageHeader';
import { useAsync } from '../hooks/useAsync';
import { useDateRange } from '../hooks/useDateRange';
import { formatInr, formatNumber } from '../utils/format';

export default function DashboardPage() {
  const { range } = useDateRange();
  const deps = [range.from, range.to];
  const summary = useAsync(() => analyticsApi.summary(range), deps);
  const daily = useAsync(() => analyticsApi.daily(range), deps);
  const funnel = useAsync(() => analyticsApi.funnel(range), deps);
  const technical = useAsync(() => analyticsApi.technical(range), deps);

  const refresh = () => [summary, daily, funnel, technical].forEach((s) => s.reload());

  return (
    <>
      <PageHeader
        eyebrow="BUSINESS + TECHNICAL OBSERVABILITY"
        title="Journey Intelligence"
        description="Customer behaviour, conversion and application health in one workspace."
        onRefresh={refresh}
      />
      <DateRangeFilter />

      <AsyncView state={summary}>
        {(s) => (
          <section className="kpis">
            <KpiCard label="Journey starts" value={formatNumber(s.started)} icon={Users} />
            <KpiCard label="Completed" value={formatNumber(s.completed)} icon={CheckCircle} />
            <KpiCard label="Conversion" value={`${s.conversionRate}%`} icon={TrendingUp} />
            <KpiCard label="Failed" value={formatNumber(s.failed)} icon={AlertTriangle} />
            <KpiCard label="Actual revenue" value={formatInr(s.revenue)} icon={TrendingUp} />
            <KpiCard label="Upload failures" value={formatNumber(s.uploadFailures)} icon={UploadCloud} />
          </section>
        )}
      </AsyncView>

      <section className="grid-2">
        <Card title="Journey trend" subtitle="Daily starts, completions and failures">
          <AsyncView state={daily}>
            {(rows) => (
              <div className="chart">
                <ResponsiveContainer>
                  <LineChart data={rows}>
                    <CartesianGrid strokeDasharray="3 3" />
                    <XAxis dataKey="day" />
                    <YAxis />
                    <Tooltip />
                    <Line dataKey="started" stroke="#2563eb" dot={false} />
                    <Line dataKey="completed" stroke="#16a34a" dot={false} />
                    <Line dataKey="failures" stroke="#dc2626" dot={false} />
                  </LineChart>
                </ResponsiveContainer>
              </div>
            )}
          </AsyncView>
        </Card>
        <Card title="Funnel by step" subtitle="Unique journeys with activity at each step">
          <AsyncView state={funnel}>
            {(rows) => (
              <div className="chart">
                <ResponsiveContainer>
                  <BarChart data={rows} layout="vertical">
                    <CartesianGrid strokeDasharray="3 3" />
                    <XAxis type="number" />
                    <YAxis type="category" dataKey="step" width={130} />
                    <Tooltip />
                    <Bar dataKey="journeys" fill="#6366f1" />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            )}
          </AsyncView>
        </Card>
      </section>

      <AsyncView state={technical}>
        {(t) => (
          <section className="grid-3">
            <Card title="Errors by service">
              <DataTable
                rows={t.errorsByService}
                rowKey={(r) => r.service}
                columns={[
                  { header: 'Service', render: (r) => r.service },
                  { header: 'Errors', render: (r) => r.errors },
                  { header: 'p95 ms', render: (r) => Math.round(r.p95Ms) },
                ]}
              />
            </Card>
            <Card title="HTTP status codes">
              <DataTable
                rows={t.statusCodes}
                rowKey={(r) => String(r.statusCode)}
                columns={[
                  { header: 'Status', render: (r) => r.statusCode },
                  { header: 'Count', render: (r) => r.count },
                ]}
              />
            </Card>
            <Card title="Top error codes">
              <DataTable
                rows={t.topErrorCodes}
                rowKey={(r) => r.errorCode}
                columns={[
                  { header: 'Error code', render: (r) => r.errorCode },
                  { header: 'Count', render: (r) => r.count },
                ]}
              />
            </Card>
          </section>
        )}
      </AsyncView>
    </>
  );
}
