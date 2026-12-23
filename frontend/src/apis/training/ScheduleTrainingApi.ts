import { ApiMessage } from '@/system/api/ApiMessage'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { TrainingContent } from '@/objects/training/training/TrainingContent'
import type { TrainingId } from '@/objects/training/training/TrainingId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  trainingId: TrainingId
  teamId: TeamId
  startsAt: string
  endsAt: string
  content: TrainingContent
  participants: AthleteId[]
}

export class ScheduleTrainingApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('ScheduleTrainingMessage', payload)
  }
}
