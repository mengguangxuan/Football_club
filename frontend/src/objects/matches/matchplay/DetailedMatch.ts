import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { ManagerPhase } from '@/objects/matches/matchplay/ManagerPhase'
import type { MatchClock } from '@/objects/matches/matchplay/timeline/MatchClock'
import type { MatchPlan } from '@/objects/matches/matchplay/lineup/MatchPlan'
import type { MatchResult } from '@/objects/matches/matchplay/MatchResult'
import type { PlayerState } from '@/objects/matches/matchplay/lineup/PlayerState'
import type { RestartKind } from '@/objects/matches/matchplay/officiating/RestartKind'
import type { Timed } from '@/objects/matches/matchplay/timeline/Timed'
import type { TimelineFact } from '@/objects/matches/matchplay/timeline/TimelineFact'

export interface DetailedMatch {
  clock: MatchClock
  phase: ManagerPhase
  score: MatchResult
  openingPlans: MatchPlan[]
  participants: Athlete[]
  playerStates: PlayerState[]
  events: Timed<TimelineFact>[]
  windowId: number | null
  restart: RestartKind | null
  pending: MatchPlan[]
}
