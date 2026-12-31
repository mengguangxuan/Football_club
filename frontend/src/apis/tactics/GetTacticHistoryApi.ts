import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { TacticId } from '@/objects/tactics/TacticId'
import type { TacticHistoryPage } from '@/objects/tactics/apiTypes/TacticHistoryPage'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
  tacticId: TacticId
  limit: number
  beforeVersion?: number
}

export class GetTacticHistoryApi extends ApiMessage<Request, TacticHistoryPage> {
  constructor(payload: Request) {
    super('GetTacticHistoryMessage', payload)
  }
}
