import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { TeamMeeting } from '@/objects/dressingroom/TeamMeeting'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
  participant?: AthleteId
  from?: string
  until?: string
}

export class GetTeamMeetingsApi extends ApiMessage<Request, TeamMeeting[]> {
  constructor(payload: Request) {
    super('GetTeamMeetingsMessage', payload)
  }
}
