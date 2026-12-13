import { Radio } from 'lucide-react';
import { useLive } from '../hooks/useLive';

const LABELS: Record<string, string> = { JOURNEY: 'events', ELK: 'logs', ADOBE: 'adobe rows' };

export function LiveIndicator() {
  const { enabled, connected, setEnabled, lastUpdateAt, lastRows } = useLive();
  const state = !enabled ? 'off' : connected === false ? 'connecting' : 'on';
  const recent = Object.entries(lastRows)
    .map(([source, n]) => `+${n} ${LABELS[source] ?? source}`)
    .join(', ');
  return (
    <div className={`live live-${state}`}>
      <button className="secondary" onClick={() => setEnabled(!enabled)} title="Toggle real-time updates">
        <Radio size={14} /> {state === 'on' ? 'Live' : state === 'connecting' ? 'Connecting…' : 'Live off'}
      </button>
      {state === 'on' && lastUpdateAt && (
        <small>
          {lastUpdateAt.toLocaleTimeString()}
          {recent && ` · ${recent}`}
        </small>
      )}
    </div>
  );
}
