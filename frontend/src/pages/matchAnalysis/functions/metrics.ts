import { group, numberOf, rows, type Row } from './readReport'

export function rate(a: unknown, b: unknown) {
  const n = numberOf(a),
    m = numberOf(b)
  return n === undefined || m === undefined || n + m === 0 ? undefined : (100 * n) / (n + m)
}
export function percentage(value?: number) {
  return value === undefined ? '—' : value.toFixed(1).replace(/\.0$/, '') + '%'
}
export function passRate(row: Row) {
  const p = group(row.passing)
  return rate(p.completed, p.failed)
}
export function crossRate(row: Row) {
  const p = group(group(row.passContext).crosses)
  const total = numberOf(p.attempts),
    unknown = numberOf(p.unresolved),
    ok = numberOf(p.completed)
  return total === undefined || unknown === undefined || ok === undefined || total === unknown
    ? undefined
    : (100 * ok) / (total - unknown)
}
export function consequences(movement: Row) {
  const losses = rows(movement.turnovers).filter((t) => (numberOf(t.shotsAgainst) ?? 0) > 0)
  return { count: losses.length, shots: losses.reduce((n, t) => n + Number(t.shotsAgainst), 0) }
}
