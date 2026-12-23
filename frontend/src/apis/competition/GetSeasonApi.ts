import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { CompetitionSeason } from '@/objects/competition/CompetitionSeason'
import type { SeasonId } from '@/objects/competition/SeasonId'

interface Request {
  worldId: CareerId
  revision?: number
  id: SeasonId
}

export class GetSeasonApi extends ApiMessage<Request, CompetitionSeason> {
  constructor(payload: Request) {
    super('GetSeasonMessage', payload)
  }
}
