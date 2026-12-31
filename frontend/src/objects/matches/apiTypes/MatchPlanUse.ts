import type { MatchId } from '../matchplay/MatchId'
import type { TeamId } from '@/objects/squad/team/TeamId'
import type { PlanUsage } from './PlanUsage'

export interface MatchPlanUse {
  matchId: MatchId
  kickoff: string
  home: TeamId
  away: TeamId
  usage: PlanUsage
}
