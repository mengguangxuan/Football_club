import { ApiMessage } from '../ApiMessage'
import type { TeamAnalysis } from './objects/matchPlayerAnalysis'

type Request = { worldId: string; matchId: string; teamId?: string }

export class GetTeamMatchStatsApi extends ApiMessage<Request, TeamAnalysis[]> {
  constructor(payload: Request) {
    super('GetTeamMatchStatsMessage', payload)
  }
}
