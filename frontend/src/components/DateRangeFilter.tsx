import { useDateRange } from '../hooks/useDateRange';

export function DateRangeFilter() {
  const { range, setRange } = useDateRange();
  return (
    <section className="filters">
      <label>
        From
        <input type="date" value={range.from} max={range.to} onChange={(e) => setRange({ ...range, from: e.target.value })} />
      </label>
      <label>
        To
        <input type="date" value={range.to} min={range.from} onChange={(e) => setRange({ ...range, to: e.target.value })} />
      </label>
    </section>
  );
}
