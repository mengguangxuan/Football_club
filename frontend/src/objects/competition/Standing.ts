import type { TeamId } from '@/objects/squad/team/TeamId'

export interface Standing {
  teamId: TeamId
  played: number
  won: number
  drawn: number
  lost: number
  goalsFor: number
  goalsAgainst: number
  points: number
}
