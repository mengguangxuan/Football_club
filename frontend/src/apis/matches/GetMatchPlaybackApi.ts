import { ApiMessage } from '../ApiMessage'
import type { MatchFrame } from './objects/match'

type Request = { worldId: string; matchId: string; afterMinute: number; throughMinute: number }

export class GetMatchPlaybackApi extends ApiMessage<Request, MatchFrame[]> {
  constructor(payload: Request) {
    super('GetMatchPlaybackMessage', payload)
  }
}
