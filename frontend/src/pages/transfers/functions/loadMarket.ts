import { GetClubFinancesApi } from '@/apis/finance/GetClubFinancesApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import { GetRegisteredSquadApi } from '@/apis/squad/GetRegisteredSquadApi'
import { GetAthletesApi } from '@/apis/athlete/GetAthletesApi'
import { read } from '@/layouts/career'
import { fixturesAt } from '@/layouts/queries'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import { live } from '@/ui/career/matches'

export async function loadMarket(at: ReadAt, team: string) {
  const base = read(at)
  const [clubs, { games }, finance] = await Promise.all([
    new GetTeamsApi(base).send(), fixturesAt(at, team), new GetClubFinancesApi(base).send(),
  ])
  const squads = await Promise.all(clubs.map(async club => ({
    club, squad: await new GetRegisteredSquadApi({ ...base, teamId: club.id }).send(),
  })))
  const members = squads.flatMap(({ club, squad }) =>
    squad.members.map(id => ({ id, club, available: squad.available.includes(id) })))
  const athletes = members.length
    ? await new GetAthletesApi({ ...base, ids: members.map(m => m.id) }).send() : []
  const byId = new Map(athletes.map(p => [p.id, p]))
  const players = members.map(m => {
    const athlete = byId.get(m.id)
    if (!athlete) throw new Error('球员资料不完整，请重新读取。')
    return { ...athlete, ...m }
  })
  return { players, clubs, finance, playing: games.some(live) }
}
