import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import type { TacticId } from '@/objects/matches/tactics/TacticId'
import type { TeamId } from '@/objects/squad/team/TeamId'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
  tacticId: TacticId
  version: number
}

export class GetTacticApi extends ApiMessage<Request, Tactic> {
  constructor(payload: Request) {
    super('GetTacticMessage', payload)
  }
}
