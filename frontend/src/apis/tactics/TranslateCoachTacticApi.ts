import { ApiMessage } from '@/system/api/ApiMessage'
import type { TranslationResult } from '@/objects/tactics/apiTypes/TranslationResult'
import type { Formation } from '@/objects/tactics/Formation'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Target } from '@/objects/tactics/directives/CoachTactic'

interface Request {
  worldId: string
  revision?: number
  teamId: string
  formation: Formation
  matchId?: string
  lineup?: Lineup
  selected?: Target
  instruction: string
}

export class TranslateCoachTacticApi extends ApiMessage<Request, TranslationResult> {
  constructor(payload: Request) {
    super('TranslateCoachTacticMessage', payload)
  }
}
