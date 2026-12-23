import { ApiMessage } from '@/system/api/ApiMessage'
import type { CompetitionSeason } from '@/objects/competition/CompetitionSeason'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  season: CompetitionSeason
}

export class AddSeasonApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('AddSeasonMessage', payload)
  }
}
