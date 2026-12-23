import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { Team } from '@/objects/squad/team/Team'
export const detailsOf = (fixture?: Match): DetailedMatch | undefined =>
  fixture &&
  ('Playing' in fixture.state
    ? fixture.state.Playing.detail
    : 'Finished' in fixture.state
      ? (fixture.state.Finished.detail ?? undefined)
      : undefined)
export const scoreOf = (fixture?: Match) =>
  fixture && ('Finished' in fixture.state ? fixture.state.Finished.result : detailsOf(fixture)?.score)
export const played = (fixture: Match) => 'Finished' in fixture.state
export const live = (fixture: Match) => 'Playing' in fixture.state
export const isHomeSide = (fixture: Match, teamId: string) => fixture.home === teamId
export const teamName = (teams: Team[], id: string) => teams.find((team) => team.id === id)?.name ?? id
