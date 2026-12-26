import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import { ApiMessage } from '@/system/api/ApiMessage'
import type { TacticRehearsal } from '@/objects/tactics/apiTypes/TacticRehearsal'
import type { Board } from '@/objects/tactics/apiTypes/Board'
import type { Scene } from '@/objects/tactics/apiTypes/Scene'
import type { RuleRef } from '@/objects/tactics/apiTypes/TacticPreview'

interface Request {
  worldId: string
  revision?: number
  teamId: string
  board: Board
  scene: Scene
  opponentBall?: FormationPoint | null
  focus: RuleRef | null
}

export class PreviewTacticRehearsalApi extends ApiMessage<Request, TacticRehearsal> {
  constructor(payload: Request) {
    super('PreviewTacticRehearsalMessage', payload)
  }
}
