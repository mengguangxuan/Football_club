import type { Action } from '@/objects/tactics/directives/CoachTactic'
import type { PracticeStage } from './PracticeStage'

export interface PracticeDecision {
  ms: number
  player: number
  stage: PracticeStage
  action: Action | null
}
