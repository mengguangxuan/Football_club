import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { RuleRef } from './TacticPreview'
import type { Scene } from './Scene'

export interface TriggerExample {
  at: ReadAt
  scene: Scene | null
  matched: RuleRef[]
}
