import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { Rule, Action, RunLimit } from '../directives/CoachTactic'
import type { LimitRef, RuleRef, TargetUse } from './TacticPreview'

export interface SituationPreview {
  at: ReadAt
  evaluations: {
    rule: RuleRef
    player: string
    action: Action
    status: 'Matched' | 'Missed' | 'Unknown'
    reasons: string[]
  }[]
  preferences: {
    player: string
    action: Action
    tendency: Rule['tendency'] | null
    effective: RuleRef[]
    overridden: RuleRef[]
    uncertain: RuleRef[]
  }[]
  constraints: { limit: RunLimit; sources: LimitRef[]; members: string[]; prohibited: boolean }[]
  gaps: TargetUse[]
}
