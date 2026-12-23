import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import type { FoundationExercise } from '@/objects/training/training/FoundationExercise'
import type { TacticalExercise } from '@/objects/training/training/TacticalExercise'
import type { TrainingSession } from '@/objects/training/training/TrainingSession'
import type { Run } from '@/layouts/useWorldWrite'

export interface TrainingPlanProps {
  at: ReadAt
  games: Match[]
  sessions: TrainingSession[]
  team: string
  roster: Athlete[]
  tactic?: Tactic
  run: Run
  busy: boolean
}
export type Exercise = FoundationExercise | TacticalExercise
