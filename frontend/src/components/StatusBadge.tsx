export function StatusBadge({ value }: { value: string }) {
  const tone = /^(UP|SUCCESS|INFO)$/i.test(value)
    ? 'ok'
    : /^(DOWN|FAILED|ERROR|FATAL|OUT_OF_SERVICE)$/i.test(value)
      ? 'bad'
      : 'warn';
  return <span className={`badge ${tone}`}>{value}</span>;
}
