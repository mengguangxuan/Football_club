import type { PointsRule } from '@/objects/competition/PointsRule'
import type { SeasonId } from '@/objects/competition/SeasonId'
import type { Standing } from '@/objects/competition/Standing'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface CompetitionSeason {
  id: SeasonId
  name: string
  startsAt: string
  endsAt: string
  teams: TeamId[]
  points: PointsRule
  initialStandings?: Standing[]
}
