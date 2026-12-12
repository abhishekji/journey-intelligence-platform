import { lazy, Suspense } from 'react';
import { Route, Routes } from 'react-router-dom';
import { Layout } from './components/Layout';

const DashboardPage = lazy(() => import('./pages/DashboardPage'));
const JourneysPage = lazy(() => import('./pages/JourneysPage'));
const LogsPage = lazy(() => import('./pages/LogsPage'));
const IngestionPage = lazy(() => import('./pages/IngestionPage'));
const SystemPage = lazy(() => import('./pages/SystemPage'));
const NotFoundPage = lazy(() => import('./pages/NotFoundPage'));

export default function App() {
  return (
    <Suspense fallback={<p className="muted">Loading…</p>}>
      <Routes>
        <Route element={<Layout />}>
          <Route index element={<DashboardPage />} />
          <Route path="journeys" element={<JourneysPage />} />
          <Route path="journeys/:journeyId" element={<JourneysPage />} />
          <Route path="logs" element={<LogsPage />} />
          <Route path="ingestion" element={<IngestionPage />} />
          <Route path="system" element={<SystemPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </Suspense>
  );
}
