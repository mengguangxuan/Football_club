import { ApiMessage } from '@/system/api/ApiMessage'
import type { MatchPlanPreview } from '@/objects/matches/apiTypes/MatchPlanPreview'
import type { MatchSelection } from '@/objects/matches/matchplay/lineup/MatchSelection'

interface Request {
  worldId: string
  revision?: number
  teamId: string
  matchId: string
  selection: MatchSelection
}

export class PreviewMatchPlanApi extends ApiMessage<Request, MatchPlanPreview> {
  constructor(payload: Request) {
    super('PreviewMatchPlanMessage', payload)
  }
}
