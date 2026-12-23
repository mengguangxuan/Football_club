import { ApiMessage } from '@/system/api/ApiMessage'
import type { CareerId } from '@/objects/career/career/CareerId'
import type { CoachConversation } from '@/objects/dressingroom/conversation/CoachConversation'
import type { TeamId } from '@/objects/squad/team/TeamId'

interface Request {
  worldId: CareerId
  revision?: number
  teamId: TeamId
}

export class GetConversationsApi extends ApiMessage<Request, CoachConversation[]> {
  constructor(payload: Request) {
    super('GetConversationsMessage', payload)
  }
}
