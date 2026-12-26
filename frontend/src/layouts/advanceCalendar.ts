import { AdvanceWorldApi } from '@/apis/timeline/AdvanceWorldApi'
import { GetTeamFixturesApi } from '@/apis/matches/GetTeamFixturesApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import { ResolveMatchSummaryApi } from '@/apis/matches/ResolveMatchSummaryApi'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { Send } from './useWorldWrite'
import { fixturesAt } from './queries'
import { calendarTarget, type CalendarChoice } from './calendarTarget'
import { GetTrainingSessionsApi } from '@/apis/training/GetTrainingSessionsApi'
import { read } from './career'

export function scheduledGames(rows: Match[], team: TeamId, target: string) {
  const unique = [...new Map(rows.map((m) => [m.id, m])).values()]
  if (unique.some((m) => 'Playing' in m.state)) throw new Error('请先完成进行中的比赛。')
  const games = unique
    .filter((m) => 'Scheduled' in m.state && Date.parse(m.kickoff) < Date.parse(target))
    .sort((a, b) => Date.parse(a.kickoff) - Date.parse(b.kickoff) || a.id.localeCompare(b.id))
  if (games.some((m) => m.home === team || m.away === team)) throw new Error('请先在比赛中心完成本队比赛。')
  return games
}

export async function advanceCalendar(at: ReadAt, team: TeamId, choice: CalendarChoice, send: Send) {
  const [{ fixture }, training] = await Promise.all([
    fixturesAt(at, team),
    new GetTrainingSessionsApi({ ...read(at), teamId: team }).send(),
  ])
  const { until: target, message } = calendarTarget(at.instant, choice, fixture, training)
  const teams = (await new GetTeamsApi(read(at)).send()).filter(t => !t.marketLeague)
  const rows: Match[] = []
  for (let i = 0; i < teams.length; i += 4) {
    const batch = await Promise.all(
      teams.slice(i, i + 4).map((t) =>
        new GetTeamFixturesApi({
          ...read(at),
          teamId: t.id,
          from: at.instant,
          until: target,
        }).send(),
      ),
    )
    rows.push(...batch.flat())
  }
  let now = Date.parse(at.instant)
  async function advance(to: string) {
    if (now < Date.parse(to)) {
      await send((write) => new AdvanceWorldApi({ write, target: to }))
      now = Date.parse(to)
    }
  }
  for (const game of scheduledGames(rows, team, target)) {
    await advance(game.kickoff)
    await send((write) => new ResolveMatchSummaryApi({ write, matchId: game.id }))
  }
  await advance(target)
  return { calendarNotice: message }
}
