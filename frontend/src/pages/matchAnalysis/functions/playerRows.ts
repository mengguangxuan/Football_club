import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { group, numberOf, rows, type Review } from '../functions/readReport'
import { throughBalls } from './throughBalls'
import { passRate } from '../functions/metrics'

export function playerRows(
  { entries, movement }: Review['sides'][number],
  detail: DetailedMatch,
  order: { column: number; direction: number },
) {
  return entries
    .map(({ id, index, stats }) => {
      const p = group(stats?.passing),
        d = group(stats?.defense)
      const state = detail.playerStates.find((s) => s.athleteId === id)
      const starter = detail.openingPlans.some((t) => t.lineup.starters.some((s) => s.athleteId === id))
      const status =
        (!stats ? '未上场' : starter ? '首发' : '替补') +
        (state && 'Dismissed' in state.status
          ? ' · 罚下'
          : state && 'Withdrawn' in state.status
            ? ' · 下场'
            : '')
      const minutes = numberOf(stats?.playedMs)
      const through = throughBalls(movement, index)
      const values = [
        minutes === undefined ? undefined : minutes / 60000,
        stats?.goals,
        p.assists,
        stats?.shots,
        p.keyPasses,
        stats && passRate(stats),
        stats && through?.attempts.length,
        stats && through?.completed,
        p.touches,
        d.won,
        stats && rows(movement.turnovers).filter((t) => t.lostBy === index).length,
      ].map(numberOf)
      return { id, index, status, values, stats }
    })
    .sort((a, b) => {
      const x = a.values[order.column],
        y = b.values[order.column]
      return x === undefined ? Number(y !== undefined) : y === undefined ? -1 : (x - y) * order.direction
    })
}
