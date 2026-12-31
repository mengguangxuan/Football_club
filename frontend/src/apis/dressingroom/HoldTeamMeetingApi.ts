import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import { ApiMessage } from '@/system/api/ApiMessage'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'
import type { RequestReply } from '@/objects/dressingroom/request/RequestReply'

interface Request {
  write: WorldWrite
  teamId: TeamId
  topic: string
  opening: string
  participants: AthleteId[]
  decisions: Record<string, RequestReply>
}

export class HoldTeamMeetingApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('HoldTeamMeetingMessage', payload)
  }
}
