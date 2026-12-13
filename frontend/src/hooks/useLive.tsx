import { createContext, ReactNode, useCallback, useContext, useMemo, useState } from 'react';

export interface LiveStatus {
  /** undefined when the current page has no live stream open. */
  connected?: boolean;
  lastUpdateAt?: Date;
  lastRows: Record<string, number>;
}

export interface LiveState extends LiveStatus {
  enabled: boolean;
  setEnabled: (on: boolean) => void;
  setStatus: (patch: Partial<LiveStatus>) => void;
}

const STORAGE_KEY = 'journey.live.enabled';
const LiveContext = createContext<LiveState>({
  enabled: false,
  setEnabled: () => undefined,
  setStatus: () => undefined,
  lastRows: {},
});

/** Holds the Live on/off switch and the connection status reported by the open stream(s). */
export function LiveProvider({ children }: { children: ReactNode }) {
  const [enabled, setEnabledState] = useState(() => localStorage.getItem(STORAGE_KEY) !== 'false');
  const [status, setStatusState] = useState<LiveStatus>({ lastRows: {} });

  const setEnabled = useCallback((on: boolean) => {
    localStorage.setItem(STORAGE_KEY, String(on));
    setEnabledState(on);
  }, []);
  const setStatus = useCallback((patch: Partial<LiveStatus>) => setStatusState((s) => ({ ...s, ...patch })), []);

  const value = useMemo<LiveState>(
    () => ({ ...status, enabled, setEnabled, setStatus }),
    [status, enabled, setEnabled, setStatus],
  );
  return <LiveContext.Provider value={value}>{children}</LiveContext.Provider>;
}

export function useLive(): LiveState {
  return useContext(LiveContext);
}
