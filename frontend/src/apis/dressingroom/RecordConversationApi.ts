import { ApiMessage } from '@/system/api/ApiMessage'
import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { WorldUpdate } from '@/objects/career/apiTypes/WorldUpdate'
import type { WorldWrite } from '@/objects/career/apiTypes/WorldWrite'

interface Request {
  write: WorldWrite
  teamId: TeamId
  athleteId: AthleteId
  playerStatement: string
  coachReply: string
}

export class RecordConversationApi extends ApiMessage<Request, WorldUpdate> {
  constructor(payload: Request) {
    super('RecordConversationMessage', payload)
  }
}
