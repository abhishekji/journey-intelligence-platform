import { useState } from 'react';
import { Bug } from 'lucide-react';
import { clearApiCalls, useApiCalls } from '../api/callLog';

/** Live list of every API call the UI made: status, latency and the requestId to grep in backend logs. */
export function DebugPanel() {
  const [open, setOpen] = useState(false);
  const calls = useApiCalls();
  const failures = calls.filter((c) => c.status === null || c.status >= 400).length;

  return (
    <aside className={`debug ${open ? 'open' : ''}`}>
      <button className="debug-toggle" onClick={() => setOpen(!open)}>
        <Bug size={14} /> API calls ({calls.length}){failures > 0 && <span className="badge bad">{failures} failed</span>}
      </button>
      {open && (
        <div className="debug-body">
          <div className="debug-actions">
            <button onClick={clearApiCalls}>Clear</button>
          </div>
          <table>
            <thead>
              <tr>
                <th>Time</th>
                <th>Request</th>
                <th>Status</th>
                <th>ms</th>
                <th>requestId</th>
              </tr>
            </thead>
            <tbody>
              {calls.map((c) => (
                <tr key={c.id} className={c.error ? 'row-error' : undefined} title={c.error}>
                  <td>{new Date(c.at).toLocaleTimeString()}</td>
                  <td>
                    {c.method} {c.url}
                  </td>
                  <td>{c.status ?? 'ERR'}</td>
                  <td>{c.durationMs}</td>
                  <td>
                    <code>{c.requestId}</code>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </aside>
  );
}
