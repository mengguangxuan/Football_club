import { GetMatchApi } from '@/apis/matches/GetMatchApi'
import { GetMatchReportApi } from '@/apis/matches/GetMatchReportApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import { ApiError } from '@/system/api/ApiMessage'
import { useQuery } from '@/system/api/useQuery'
import { detailsOf, played } from '@/ui/career/matches'
import { readReport } from '../functions/readReport'

export function useMatchAnalysis(worldId: string, matchId: string, revision: number) {
  return useQuery(JSON.stringify([worldId, matchId, revision]), async () => {
    if (!Number.isSafeInteger(revision) || revision < 0) throw new Error('无效的历史版本。')
    const input = { worldId, matchId, revision }
    const game = await new GetMatchApi(input).send()
    if (!played(game)) return { message: '此版本的比赛尚未结束。' }
    const detail = detailsOf(game)
    if (!detail) return { message: '简赛只有比分，没有详细统计。' }
    const [report, teams] = await Promise.all([
      new GetMatchReportApi(input).send().catch((e) => {
        if (e instanceof ApiError && e.status === 404) throw new Error('此版本没有比赛报告。')
        throw e
      }),
      new GetTeamsApi({ worldId, revision }).send(),
    ])
    return { detail, teams, review: readReport(report, game, revision) }
  })
}
