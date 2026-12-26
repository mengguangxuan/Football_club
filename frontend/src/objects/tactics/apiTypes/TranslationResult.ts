import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { CoachTactic } from '../directives/CoachTactic'

export type Translation =
  | { Proposed: Pick<CoachTactic, 'name' | 'rules' | 'runLimits'> & { explanation: string } }
  | { NeedsClarification: { question: string } }
  | { Unsupported: { requirements: string[] } }
  | { Unverified: Record<string, never> }

export interface TranslationItem {
  source: string
  translation: Translation
}

export interface TranslationResult {
  at: ReadAt
  items: TranslationItem[]
}
