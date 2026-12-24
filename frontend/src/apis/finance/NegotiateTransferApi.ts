import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import { ApiMessage } from '@/system/api/ApiMessage'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  teamId: TeamId
  seller: TeamId
  athleteId: AthleteId
  offerEur: number | null
  reason: string
}

export class NegotiateTransferApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('NegotiateTransferMessage', payload)
  }
}
