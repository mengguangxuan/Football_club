import { GetAthletesApi } from '@/apis/athlete/GetAthletesApi'
import { GetRegisteredSquadApi } from '@/apis/squad/GetRegisteredSquadApi'
import { GetSeasonsApi } from '@/apis/competition/GetSeasonsApi'
import { GetTeamFixturesApi } from '@/apis/matches/GetTeamFixturesApi'
import { GetTeamTacticsApi } from '@/apis/tactics/GetTeamTacticsApi'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { TeamId } from '@/objects/squad/team/TeamId'
import { read } from './career'
import { live, played } from '@/ui/career/matches'
import { numberedRoster } from '@/ui/career/players'

export async function squadAt(at: ReadAt, teamId: TeamId) {
  const squad = await new GetRegisteredSquadApi({ ...read(at), teamId }).send()
  const roster = squad.members.length
    ? await new GetAthletesApi({ ...read(at), ids: squad.members }).send()
    : []
  return { squad, roster: numberedRoster(roster, squad.shirtNumbers) }
}

export async function tacticAt(at: ReadAt, teamId: TeamId) {
  const tactics = await new GetTeamTacticsApi({ ...read(at), teamId }).send()
  const tactic = tactics.at(-1)
  if (!tactic) throw new Error('当前球队没有可用战术。')
  return tactic
}

export async function selectionAt(at: ReadAt, teamId: TeamId) {
  const [members, tactic] = await Promise.all([squadAt(at, teamId), tacticAt(at, teamId)])
  return { ...members, tactic }
}

export async function fixturesAt(at: ReadAt, teamId: TeamId) {
  const seasons = (await new GetSeasonsApi(read(at)).send())
    .filter((s) => s.teams.includes(teamId))
    .sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt))
  const games = seasons.length
    ? await new GetTeamFixturesApi({
        ...read(at),
        teamId,
        from: seasons[0].startsAt,
        until: seasons
          .map((s) => s.endsAt)
          .sort()
          .at(-1)!,
      }).send()
    : []
  const fixture = games.find(live) ?? games.find((game) => !played(game))
  const season = seasons.find((s) => s.id === fixture?.seasonId) ?? seasons.at(-1)
  return { games, fixture, season }
}
