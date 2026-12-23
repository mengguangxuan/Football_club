import type { Match } from '@/objects/matches/matchplay/Match'
import { GetMatchReportApi } from '@/apis/matches/GetMatchReportApi'
import { ApiError } from '@/system/api/ApiMessage'
import { readReport } from '../functions/readReport'

export async function loadReview(game: Match, worldId: string, revision: number) {
  const report = await new GetMatchReportApi({ worldId, matchId: game.id, revision }).send().catch((e) => {
    if (e instanceof ApiError && e.status === 404) throw new Error('此版本没有比赛报告。')
    throw e
  })
  return readReport(report, game, revision)
}
