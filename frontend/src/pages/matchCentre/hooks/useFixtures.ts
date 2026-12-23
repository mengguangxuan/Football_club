import { GetMatchApi } from '@/apis/matches/GetMatchApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import { useEffect } from 'react'
import { useCareer, read } from '@/layouts/career'
import { fixturesAt } from '@/layouts/queries'
import { useQuery } from '@/system/api/useQuery'
import { matchPath } from '@/navigation'

export function useFixtures(id?: string) {
  const { at, team } = useCareer()
  const query = useQuery(JSON.stringify([at, team, id]), async () => {
    const [{ games, fixture }, teams] = await Promise.all([
      fixturesAt(at, team),
      new GetTeamsApi(read(at)).send(),
    ])
    const selected = id ? games.find((g) => g.id === id) : (fixture ?? games.at(-1))
    const game = selected ? await new GetMatchApi({ ...read(at), matchId: selected.id }).send() : undefined
    return { games, fixture, teams, game }
  })
  const selectedId = query.state.status === 'ready' ? query.state.data.game?.id : undefined
  useEffect(() => {
    if (!id && selectedId) location.replace(matchPath(selectedId))
  }, [id, selectedId])
  return query
}
