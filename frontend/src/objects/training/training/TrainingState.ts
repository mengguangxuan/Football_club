import type { TrainingEffect } from '@/objects/training/training/TrainingEffect'

export type TrainingState =
  { Scheduled: Record<string, never> } | { Completed: { effects: TrainingEffect[] } }
