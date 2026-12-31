import type { ManagerPhase } from '../matchplay/ManagerPhase'
import type { PlanInterval } from './PlanInterval'
import type { TacticVersionRef } from './TacticVersionRef'

export type PlanUsage =
  | { NoDetail: Record<string, never> }
  | { Registered: { tactic: TacticVersionRef } }
  | { Played: { phase: ManagerPhase; intervals: PlanInterval[]; pending: TacticVersionRef | null } }
