import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { CompetitionSeason } from '@/objects/competition/CompetitionSeason'

interface Request {
  worldId: CareerId
  revision?: number
}

export class GetSeasonsApi extends ApiMessage<Request, CompetitionSeason[]> {
  constructor(payload: Request) {
    super('GetSeasonsMessage', payload)
  }
}
