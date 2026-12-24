import { marketClub } from './clubNames'
import { GetClubFinancesApi } from '@/apis/finance/GetClubFinancesApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import { GetMarketSquadsApi } from '@/apis/squad/GetMarketSquadsApi'
import { GetAthletesApi } from '@/apis/athlete/GetAthletesApi'
import { read } from '@/layouts/career'
import { fixturesAt } from '@/layouts/queries'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import { live } from '@/ui/career/matches'

export async function loadMarket(at: ReadAt, team: string) {
  const base = read(at)
  const [rawClubs, { games }, finance, members] = await Promise.all([
    new GetTeamsApi(base).send(), fixturesAt(at, team), new GetClubFinancesApi(base).send(), new GetMarketSquadsApi(base).send(),
  ])
  const clubs = rawClubs.map(marketClub)
  const teams = new Map(clubs.map(c => [c.id, c]))
  const athletes = members.length
    ? await new GetAthletesApi({ ...base, ids: members.map(m => m.athleteId) }).send() : []
  const byId = new Map(athletes.map(p => [p.id, p]))
  const players = members.map(m => {
    const athlete = byId.get(m.athleteId)
    const club = teams.get(m.teamId)
    if (!athlete || !club) throw new Error('球员资料不完整，请重新读取。')
    const until = athlete.condition.unavailableUntil
    return { ...athlete, club, available: !until || Date.parse(until) <= Date.parse(at.instant) }
  })
  return { players, clubs, finance, playing: games.some(live) }
}
