import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { CompetitionSeason } from '@/objects/competition/CompetitionSeason'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { Standing } from '@/objects/competition/Standing'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import type { Team } from '@/objects/squad/team/Team'
import type { TrainingSession } from '@/objects/training/training/TrainingSession'
import type { DeskPage } from '@/navigation'

export interface OverviewProps {
  teams: Team[]
  games: Match[]
  season?: CompetitionSeason
  training: TrainingSession[]
  now: string
  team: string
  fixture?: Match
  tactic?: Tactic
  lineup?: Lineup
  roster: Athlete[]
  standings: Standing[] | null
  standingsError: boolean
  navigate: (page: DeskPage) => void
  onContinue: () => void
  busy: boolean
}
