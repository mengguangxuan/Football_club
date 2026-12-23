import type { Match } from '@/objects/matches/matchplay/Match'
import type { MatchReport } from '@/objects/matches/apiTypes/MatchReport'
import { scoreOf } from '@/ui/career/matches'

export type Row = Record<string, unknown>
export function isRow(value: unknown): value is Row {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}
export function group(value: unknown): Row {
  return isRow(value) ? value : {}
}
export function rows(value: unknown): Row[] {
  return Array.isArray(value) ? value.filter(isRow) : []
}
export function numberOf(value: unknown) {
  return typeof value === 'number' && Number.isFinite(value) ? value : undefined
}
export function display(value: unknown) {
  return numberOf(value)?.toLocaleString('zh-CN', { maximumFractionDigits: 2 }) ?? '未采集'
}
export function readReport(report: MatchReport, game: Match, revision: number) {
  if (report.schemaVersion !== 9 || report.rulesVersion !== 11) throw new Error('暂不支持该报告版本。')
  const score = scoreOf(game)
  if (
    report.matchId !== game.id ||
    !Number.isInteger(report.revision) ||
    report.revision < 0 ||
    report.revision > revision ||
    report.teamIds?.[0] !== game.home ||
    report.teamIds[1] !== game.away ||
    !score ||
    !report.score ||
    score.homeGoals !== report.score.homeGoals ||
    score.awayGoals !== report.score.awayGoals ||
    !report.halfTime ||
    ![report.halfTime.homeGoals, report.halfTime.awayGoals].every(Number.isFinite)
  )
    throw new Error('报告与所选比赛或版本不匹配。')
  const data = group(report.statistics)
  const coverage = group(data.coverage)
  if (!Object.keys(coverage).length || !Array.isArray(data.players) || !data.players.every(isRow))
    throw new Error('报告缺少覆盖说明或球员数据。')
  function identity(side: number, index: unknown) {
    if (
      (side !== 0 && side !== 1) ||
      typeof index !== 'number' ||
      !Number.isInteger(index) ||
      !report.squads[side]?.[index]
    )
      throw new Error('报告中的球员下标无效。')
    return report.squads[side][index]
  }
  const players = new Map<string, Row>()
  for (const player of data.players)
    players.set(identity(numberOf(player.side) ?? -1, player.squadIndex), player)
  const sides = [0, 1].map((side) => {
    const team = rows(data.teams).find((t) => t.side === side)
    if (!team || !Array.isArray(report.squads[side])) throw new Error('报告缺少球队或报名表。')
    const movement = group(team.movement)
    for (const [key, fields] of Object.entries({
      passes: ['passer', 'receiver'],
      network: ['passer', 'receiver'],
      shotAttempts: ['shooter'],
      turnovers: ['lostBy', 'recoveredBy'],
    })) {
      const items = movement[key]
      if (!Array.isArray(items) || !items.every(isRow)) throw new Error('无法读取比赛明细 ' + key)
      for (const item of items)
        for (const field of fields) {
          if (field === 'receiver' && key === 'passes' && item[field] === null) continue
          identity(field === 'recoveredBy' ? 1 - side : side, item[field])
        }
    }
    return {
      team,
      movement,
      entries: report.squads[side].map((id, index) => ({ id, index, stats: players.get(id) })),
    }
  })
  return { report, sides, coverage }
}
export type Review = ReturnType<typeof readReport>
