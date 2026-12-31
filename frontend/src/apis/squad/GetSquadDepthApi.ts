import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { Formation } from '@/objects/tactics/Formation'
import type { LineupAssignment } from '@/objects/matches/matchplay/lineup/LineupAssignment'
import type { SquadDepth } from '@/objects/squad/apiTypes/SquadDepth'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
  formation: Formation
  locked?: LineupAssignment[]
}

export class GetSquadDepthApi extends ApiMessage<Request, SquadDepth> {
  constructor(payload: Request) {
    super('GetSquadDepthMessage', payload)
  }
}
