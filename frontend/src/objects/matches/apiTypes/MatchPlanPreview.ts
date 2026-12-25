import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { Position } from '@/objects/athlete/athlete/Position'
import type { LimitRef, RuleRef } from '@/objects/tactics/apiTypes/TacticPreview'
import type { MatchSelection } from '../matchplay/lineup/MatchSelection'
import type { LineupAssignment } from '../matchplay/lineup/LineupAssignment'

type TargetGap =
  | { NotRegistered: { player: string } }
  | { Substitute: { player: string } }
  | { Withdrawn: { player: string } }
  | { Dismissed: { player: string } }
  | { Vacant: { position: string } }
  | { AbsentKind: { kind: Position } }
  | { KeeperExcluded: { player: string } }
type Candidates = { eligible: LineupAssignment[]; unavailable: TargetGap[] }
type Shortfall = { player: string; attribute: string; required: number; actual: number }
type TargetAssignment =
  | { Executor: { rule: RuleRef; candidates: Candidates } }
  | { Carrier: { rule: RuleRef; candidates: Candidates; shortfalls: Shortfall[] } }
  | { RunGroup: { limit: LimitRef; candidates: Candidates } }

export interface MatchPlanPreview {
  at: ReadAt
  matchId: string
  teamId: string
  selection: MatchSelection
  assignments: TargetAssignment[]
}
