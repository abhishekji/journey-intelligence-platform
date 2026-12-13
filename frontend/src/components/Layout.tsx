import { Activity, FileSearch, LayoutDashboard, Route, ScrollText, UploadCloud } from 'lucide-react';
import { NavLink, Outlet } from 'react-router-dom';
import { DebugPanel } from './DebugPanel';
import { ErrorBoundary } from './ErrorBoundary';
import { LiveIndicator } from './LiveIndicator';

const links = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/journeys', label: 'Journeys', icon: Route },
  { to: '/logs', label: 'Logs', icon: ScrollText },
  { to: '/ingestion', label: 'Ingestion', icon: UploadCloud },
  { to: '/system', label: 'System', icon: Activity },
];

export function Layout() {
  return (
    <div className="shell">
      <nav className="sidebar">
        <div className="brand">
          <FileSearch size={20} />
          <span>Journey Intelligence</span>
        </div>
        {links.map(({ to, label, icon: Icon, end }) => (
          <NavLink key={to} to={to} end={end} className={({ isActive }) => (isActive ? 'active' : undefined)}>
            <Icon size={16} /> {label}
          </NavLink>
        ))}
        <LiveIndicator />
      </nav>
      <main>
        <ErrorBoundary>
          <Outlet />
        </ErrorBoundary>
        <footer>
          Demo data is synthetic. Adobe aggregate rows do not identify individual customers. Revenue and abandonment
          must be based on authoritative business events and agreed business rules.
        </footer>
      </main>
      <DebugPanel />
    </div>
  );
}
