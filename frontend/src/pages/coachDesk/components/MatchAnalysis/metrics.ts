import type { TurnoverImpact } from '../../../../apis/matches/objects/matchRelations'
import type { MatchPlayerAnalysis, FieldStats, ZonePassing } from '../../../../apis/matches/objects/matchPlayerAnalysis'

export function ratio(count: number, total: number) {
  return total ? Math.round(count * 100 / total) + '%' : '—'
}

export function rate(zone: ZonePassing) {
  return ratio(zone.completed, zone.resolved) + ' (' + zone.completed + '/' + zone.resolved + ')'
}

export function teamTotal(players: MatchPlayerAnalysis[], get: (player: MatchPlayerAnalysis) => number | null) {
  const values = players.map(get)
  return values.length && values.every(v => v != null) ? values.reduce((a, b) => a + b, 0) : null
}

export function territory(s: FieldStats) {
  return s.finalThirdLeft + s.finalThirdCentre + s.finalThirdRight
}

export function lossZone(loss: TurnoverImpact, home: boolean) {
  if (!loss.at) return '未定位'
  const x = home ? loss.at.x : 100 - loss.at.x
  return x < 100 / 3 ? '后场' : x < 200 / 3 ? '中场' : '前场'
}

export function quickShot(loss: TurnoverImpact) {
  return loss.shots.some(s => s.engineStep != null && s.engineStep - loss.turnover.after.startStep <= 6)
}
