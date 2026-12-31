import type { MatchClock } from '../matchplay/timeline/MatchClock'
import type { TacticVersionRef } from './TacticVersionRef'

export interface PlanInterval {
  tactic: TacticVersionRef
  from: MatchClock
  until: MatchClock
  active: boolean
}
