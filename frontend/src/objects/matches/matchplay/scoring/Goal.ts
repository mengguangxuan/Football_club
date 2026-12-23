import type { GoalCredit } from '@/objects/matches/matchplay/scoring/GoalCredit'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface Goal {
  teamId: TeamId
  credit: GoalCredit | null
}
