import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { ConditionSample } from '@/objects/athlete/apiTypes/ConditionSample'

interface Request {
  worldId: CareerId
  revision?: number
  ids: AthleteId[]
  from: string
  until: string
}

export class GetConditionHistoryApi extends ApiMessage<Request, ConditionSample[]> {
  constructor(payload: Request) {
    super('GetConditionHistoryMessage', payload)
  }
}
