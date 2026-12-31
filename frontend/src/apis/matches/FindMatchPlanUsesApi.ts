import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { MatchPlanUse } from '@/objects/matches/apiTypes/MatchPlanUse'
import type { TacticVersionRef } from '@/objects/matches/apiTypes/TacticVersionRef'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface FindMatchPlanUsesRequest {
  worldId: CareerId
  revision?: number
  teamId: TeamId
  versions: TacticVersionRef[]
  from?: string
  until?: string
}

export class FindMatchPlanUsesApi extends ApiMessage<FindMatchPlanUsesRequest, MatchPlanUse[]> {
  constructor(payload: FindMatchPlanUsesRequest) {
    super('FindMatchPlanUsesMessage', payload)
  }
}
