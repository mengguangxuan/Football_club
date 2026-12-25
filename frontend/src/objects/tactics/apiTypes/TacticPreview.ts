import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { Position } from '@/objects/athlete/athlete/Position'
import type { Tactic } from '../Tactic'
import type { Rule, RunLimit } from '../directives/CoachTactic'

export interface RuleRef { entryId: string; index: number }
export interface LimitRef { entryId: string; index: number }
export type TargetUse =
  | { Executor: { rule: RuleRef } }
  | { Carrier: { rule: RuleRef } }
  | { RunGroup: { limit: LimitRef } }

export type TacticProblem =
  | { DuplicateEntry: { id: string; indices: number[] } }
  | { WrongSize: { count: number } }
  | { GoalkeeperCount: { count: number } }
  | { DuplicatePosition: { id: string } }
  | { OutsidePitch: { id: string } }
  | { ChangedPositionOrder: Record<string, never> }
  | { EmptyEntry: { id: string } }
  | { BlankText: { id: string } }
  | { TooManyDirectives: { rules: number; limits: number } }
  | { UnknownPosition: { at: TargetUse; id: string } }
  | { UnresolvedPlayers: { requested: string[] } }
  | { ConflictingRules: { first: RuleRef; second: RuleRef } }
  | { InvalidInstructions: Record<string, never> }
  | { InvalidVersion: Record<string, never> }

export type TacticNotice =
  | { NoMatchingPosition: { at: TargetUse; kind: Position } }
  | { PlayerOutsideSquad: { at: TargetUse; id: string } }
  | { DuplicateRule: { duplicate: RuleRef; retained: RuleRef } }
  | { CombinedLimits: { inputs: LimitRef[]; effective: RunLimit } }

export interface TacticPreview {
  at: ReadAt
  review:
    | { Rejected: { problems: TacticProblem[] } }
    | { Ready: {
        candidate: Tactic
        notices: TacticNotice[]
        directives: { rules: Rule[]; runLimits: RunLimit[] }
        sources: { rules: RuleRef[][]; limits: LimitRef[][] }
      } }
}
