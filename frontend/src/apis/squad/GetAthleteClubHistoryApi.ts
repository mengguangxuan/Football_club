import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { SquadMembership } from '@/objects/squad/team/SquadMembership'

interface Request {
  worldId: CareerId
  revision?: number
  ids: AthleteId[]
  from: string
  until: string
}

export class GetAthleteClubHistoryApi extends ApiMessage<Request, SquadMembership[]> {
  constructor(payload: Request) {
    super('GetAthleteClubHistoryMessage', payload)
  }
}
