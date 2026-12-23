import { ApiMessage } from '@/system/api/ApiMessage'
import type { AthleteAction } from '@/objects/dressingroom/athleteAction/AthleteAction'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'

interface Request {
  worldId: CareerId
  teamId: TeamId
  publicOnly?: boolean
}

export class GetAthleteActionsApi extends ApiMessage<Request, AthleteAction[]> {
  constructor(payload: Request) {
    super('GetAthleteActionsMessage', payload)
  }
}
