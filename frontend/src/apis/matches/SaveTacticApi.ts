import { ApiMessage } from '@/system/api/ApiMessage'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  teamId: TeamId
  tactic: Tactic
}

export class SaveTacticApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('SaveTacticMessage', payload)
  }
}
