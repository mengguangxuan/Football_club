import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { AppearanceGame } from '@/objects/matches/apiTypes/AppearanceGame'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
  ids: AthleteId[]
  from: string
  until: string
}

export class GetPlayerAppearanceHistoryApi extends ApiMessage<Request, AppearanceGame[]> {
  constructor(payload: Request) {
    super('GetPlayerAppearanceHistoryMessage', payload)
  }
}
