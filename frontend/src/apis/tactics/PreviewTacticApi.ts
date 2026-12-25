import { ApiMessage } from '@/system/api/ApiMessage'
import type { TacticPreview } from '@/objects/tactics/apiTypes/TacticPreview'
import type { TacticProposal } from '@/objects/tactics/apiTypes/TacticProposal'

interface Request {
  worldId: string
  revision?: number
  teamId: string
  proposal: TacticProposal
}

export class PreviewTacticApi extends ApiMessage<Request, TacticPreview> {
  constructor(payload: Request) {
    super('PreviewTacticMessage', payload)
  }
}
