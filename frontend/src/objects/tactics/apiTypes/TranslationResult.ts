import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { CoachTactic } from '../directives/CoachTactic'

export type Translation =
  | { Proposed: Pick<CoachTactic, 'name' | 'rules' | 'runLimits'> & { explanation: string } }
  | { NeedsClarification: { question: string } }
  | { Unsupported: { requirements: string[] } }

export interface TranslationResult {
  at: ReadAt
  translation: Translation
}
