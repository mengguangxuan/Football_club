import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { RivalryFocus } from '@/objects/dressingroom/relationship/RivalryFocus'

export type RelationshipKind =
  | { Rivalry: { focus: RivalryFocus[] } }
  | { Score: { value: number } }
  | { Following: Record<string, never> }
  | { PlayingTimeGrievance: Record<string, never> }
  | { Trust: Record<string, never> }
  | { Distrust: Record<string, never> }
  | { Mentorship: Record<string, never> }
  | { PersonalConflict: Record<string, never> }
  | { TacticalDisagreement: Record<string, never> }
  | { DisciplinaryTension: Record<string, never> }
  | { PerceivedFavoritism: { favored: AthleteId } }
