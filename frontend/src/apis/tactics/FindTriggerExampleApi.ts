import { ApiMessage } from '@/system/api/ApiMessage'
import type { TriggerExample } from '@/objects/tactics/apiTypes/TriggerExample'
import type { Board } from '@/objects/tactics/apiTypes/Board'
import type { RuleRef } from '@/objects/tactics/apiTypes/TacticPreview'

interface Request {
  worldId: string
  revision?: number
  teamId: string
  board: Board
  focus: RuleRef | null
}

export class FindTriggerExampleApi extends ApiMessage<Request, TriggerExample> {
  constructor(payload: Request) {
    super('FindTriggerExampleMessage', payload)
  }
}
