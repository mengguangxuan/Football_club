import { ApiMessage } from '@/system/api/ApiMessage'
import type { SituationPreview } from '@/objects/tactics/apiTypes/SituationPreview'
import type { Board } from '@/objects/tactics/apiTypes/Board'
import type { Scene } from '@/objects/tactics/apiTypes/Scene'

interface Request {
  worldId: string
  revision?: number
  teamId: string
  board: Board
  scene: Scene
}

export class PreviewBoardSituationApi extends ApiMessage<Request, SituationPreview> {
  constructor(payload: Request) {
    super('PreviewBoardSituationMessage', payload)
  }
}
