export const formatNumber = (n: number | undefined | null): string => Number(n ?? 0).toLocaleString('en-IN');

export const formatInr = (n: number | undefined | null): string => `₹${formatNumber(n)}`;

export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return '—';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString();
}

export function formatDuration(totalSeconds: number): string {
  const h = Math.floor(totalSeconds / 3600);
  const m = Math.floor((totalSeconds % 3600) / 60);
  return h > 0 ? `${h}h ${m}m` : `${m}m ${totalSeconds % 60}s`;
}
