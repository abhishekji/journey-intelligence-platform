import type { LucideIcon } from 'lucide-react';

export function KpiCard({ label, value, icon: Icon }: { label: string; value: string; icon: LucideIcon }) {
  return (
    <article className="kpi">
      <span>{label}</span>
      <Icon size={18} />
      <strong>{value}</strong>
    </article>
  );
}
