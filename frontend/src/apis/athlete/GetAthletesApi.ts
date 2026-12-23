import { ApiMessage } from '@/system/api/ApiMessage'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { CareerId } from '@/objects/career/career/CareerId'

interface Request {
  worldId: CareerId
  revision?: number
  ids: AthleteId[]
}

export class GetAthletesApi extends ApiMessage<Request, Athlete[]> {
  constructor(payload: Request) {
    super('GetAthletesMessage', payload)
  }
}
