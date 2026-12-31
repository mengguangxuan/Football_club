import type { CoachId } from '@/objects/squad/coach/CoachId'

export interface TacticVersionInfo {
  version: number
  revision: number
  coachId: CoachId | null
}
