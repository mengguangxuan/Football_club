import { numberOf, type Row } from './readReport'
export function project(point: Row, side: number) {
  const x = numberOf(point.xMeters),
    y = numberOf(point.yMeters),
    d = side === 0 ? 1 : -1
  if (x === undefined || y === undefined) return
  return { x: (100 * (55 + d * x)) / 110, y: (100 * (36 - d * y)) / 72 }
}
export function zone(point: Row, side: number) {
  const x = project(point, side)?.x
  return x === undefined ? '未知' : x < 100 / 3 ? '后场' : x > 200 / 3 ? '前场' : '中场'
}
export function heat(halves: Row[]) {
  const bins = Array<number>(60).fill(0)
  let samples = 0
  for (const half of halves) {
    const count = numberOf(half.samples)
    if (
      count === undefined ||
      !Array.isArray(half.heat) ||
      half.heat.length !== 60 ||
      !half.heat.every(Number.isFinite)
    )
      return []
    samples += count
    half.heat.forEach((value, index) => (bins[index] += value))
  }
  return samples ? bins.map((n) => n / samples) : []
}
