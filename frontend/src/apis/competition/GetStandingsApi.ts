import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { SeasonId } from '@/objects/competition/SeasonId'
import type { Standing } from '@/objects/competition/Standing'

interface Request {
  worldId: CareerId
  revision?: number
  seasonId: SeasonId
}

export class GetStandingsApi extends ApiMessage<Request, Standing[]> {
  constructor(payload: Request) {
    super('GetStandingsMessage', payload)
  }
}
