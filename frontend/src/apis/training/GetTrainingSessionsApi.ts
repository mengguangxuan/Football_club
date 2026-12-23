import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { TrainingSession } from '@/objects/training/training/TrainingSession'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
}

export class GetTrainingSessionsApi extends ApiMessage<Request, TrainingSession[]> {
  constructor(payload: Request) {
    super('GetTrainingSessionsMessage', payload)
  }
}
