import type { ReactNode } from 'react';
import { RefreshCw } from 'lucide-react';

export function PageHeader({
  eyebrow,
  title,
  description,
  onRefresh,
  children,
}: {
  eyebrow: string;
  title: string;
  description?: string;
  onRefresh?: () => void;
  children?: ReactNode;
}) {
  return (
    <header className="page-header">
      <div>
        <small>{eyebrow}</small>
        <h1>{title}</h1>
        {description && <p>{description}</p>}
      </div>
      <div className="header-actions">
        {children}
        {onRefresh && (
          <button onClick={onRefresh}>
            <RefreshCw size={16} /> Refresh
          </button>
        )}
      </div>
    </header>
  );
}
