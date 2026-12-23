import type { FoundationExercise } from '@/objects/training/training/FoundationExercise'
import type { TacticId } from '@/objects/matches/tactics/TacticId'
import type { TacticalExercise } from '@/objects/training/training/TacticalExercise'

export type TrainingContent =
  | { Foundation: { exercise: FoundationExercise } }
  | { Tactical: { exercise: TacticalExercise; tacticId: TacticId; version: number; slots: string[] } }
