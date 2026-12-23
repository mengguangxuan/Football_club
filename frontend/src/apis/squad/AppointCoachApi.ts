import { ApiMessage } from '@/system/api/ApiMessage'
import type { CoachControl } from '@/objects/squad/coach/CoachControl'
import type { CoachId } from '@/objects/squad/coach/CoachId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  teamId: TeamId
  coachId: CoachId
  control: CoachControl
}

export class AppointCoachApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('AppointCoachMessage', payload)
  }
}
