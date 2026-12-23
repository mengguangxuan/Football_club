import { loadReview } from '../functions/loadReview'
import { GetMatchApi } from '@/apis/matches/GetMatchApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import { useQuery } from '@/system/api/useQuery'
import { detailsOf, played } from '@/ui/career/matches'

export function useMatchAnalysis(worldId: string, matchId: string, revision: number) {
  return useQuery(JSON.stringify([worldId, matchId, revision]), async () => {
    if (!Number.isSafeInteger(revision) || revision < 0) throw new Error('无效的历史版本。')
    const input = { worldId, matchId, revision }
    const game = await new GetMatchApi(input).send()
    if (!played(game)) return { message: '此版本的比赛尚未结束。' }
    const detail = detailsOf(game)
    if (!detail) return { message: '简赛只有比分，没有详细统计。' }
    const [review, teams] = await Promise.all([
      loadReview(game, worldId, revision),
      new GetTeamsApi({ worldId, revision }).send(),
    ])
    return { detail, teams, review }
  })
}
