import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { SharedPlayingTime } from '@/objects/matches/apiTypes/SharedPlayingTime'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
  ids: AthleteId[]
  from: string
  until: string
}

export class GetSharedPlayingTimeApi extends ApiMessage<Request, SharedPlayingTime> {
  constructor(payload: Request) {
    super('GetSharedPlayingTimeMessage', payload)
  }
}
