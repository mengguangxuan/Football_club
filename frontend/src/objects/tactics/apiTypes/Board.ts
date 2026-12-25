import type { LineupAssignment } from '@/objects/matches/matchplay/lineup/LineupAssignment'
import type { TacticDraft } from './TacticProposal'

export interface Board {
  draft: TacticDraft
  assignments: LineupAssignment[]
}
