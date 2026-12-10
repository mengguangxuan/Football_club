import type { Appointment } from '../../squad/objects/squad'

export type TrainingContent =
  | { Foundation: { exercise: 'Recovery' | 'Conditioning' | 'Technique' } }
  | { Tactical: { exercise: 'BuildUp' | 'Overlap' | 'CoverTransition'; tacticId: string; version: number; slots: string[] } }
export type TrainingState =
  | { Scheduled: Record<string, never> }
  | { Completed: { effects: { athleteId: string; fitnessBefore: number; fitnessAfter: number; leftEarly?: boolean | null }[] } }
export interface Training {
  id: string; teamId: string; coach: Appointment; startsAt: string; endsAt: string
  content: TrainingContent; participants: string[]; state: TrainingState
}
