import type { Shot } from '@/objects/matches/matchplay/scoring/Shot'
import type { CardShown } from '@/objects/matches/matchplay/officiating/CardShown'
import type { Foul } from '@/objects/matches/matchplay/officiating/Foul'
import type { FullTime } from '@/objects/matches/matchplay/timeline/FullTime'
import type { Goal } from '@/objects/matches/matchplay/scoring/Goal'
import type { HalfTime } from '@/objects/matches/matchplay/timeline/HalfTime'
import type { MatchPlan } from '@/objects/matches/matchplay/lineup/MatchPlan'
import type { Substitution } from '@/objects/matches/matchplay/lineup/Substitution'

export type TimelineFact =
  | { Foul: Foul }
  | { CardShown: CardShown }
  | { Shot: Shot }
  | { Goal: Goal }
  | { MatchPlan: MatchPlan }
  | { Substitution: Substitution }
  | { HalfTime: HalfTime }
  | { FullTime: FullTime }
