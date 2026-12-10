import type { CareerState } from '../../../apis/career/objects/career'
import type { TrainingContent } from '../../../apis/training/objects/training'
import type { Fixture, Lineup, MatchAction, MatchClock, MatchDetails, MatchFrame, MatchPlan, PitchPoint, Tactic } from '../../../apis/matches/objects/match'
import type { Athlete, Position } from '../../../apis/squad/objects/squad'
import { clubTacticId, opponentTacticId } from './tactics'

export const dateLabel = (date: string, options?: Intl.DateTimeFormatOptions) =>
  new Intl.DateTimeFormat('zh-CN', { timeZone: 'Asia/Shanghai', month: 'long', day: 'numeric', ...options }).format(new Date(date))
export const dateTime = (date: string) => dateLabel(date, { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
export const clockLabel = (date: string) => dateLabel(date, { month: undefined, day: undefined, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })
export const teamName = (state: CareerState, id: string) => state.teams.find(team => team.id === id)?.name ?? id
export const playerName = (athletes: Athlete[], id: string) => athletes.find(player => player.id === id)?.profile.name ?? id
export const detailsOf = (fixture?: Fixture): MatchDetails | undefined =>
  fixture && ('Playing' in fixture.state ? fixture.state.Playing.detail
    : 'Finished' in fixture.state ? fixture.state.Finished.detail ?? undefined : undefined)
export const scoreOf = (fixture?: Fixture) => fixture && ('Finished' in fixture.state ? fixture.state.Finished.result : detailsOf(fixture)?.score)
export const played = (fixture: Fixture) => 'Finished' in fixture.state
export const live = (fixture: Fixture) => 'Playing' in fixture.state
export const isHomeSide = (fixture: Fixture, teamId: string) => fixture.home === teamId
export const clubGames = (state: CareerState, teamId: string) => state.matches
  .filter(match => match.home === teamId || match.away === teamId)
  .sort((a, b) => a.kickoff.localeCompare(b.kickoff))
export const managedTeam = (state: CareerState) => state.appointments.find(a =>
  a.control === 'Player' && a.startsAt <= state.at && (!a.endsAt || a.endsAt > state.at))?.teamId ?? state.teams[0]?.id ?? ''
export const currentTactic = (state: CareerState, opponent = false) =>
  [...state.tactics].reverse().find(tactic => tactic.id === (opponent ? opponentTacticId : clubTacticId))
  ?? state.tactics.at(-1)
export const isAvailable = (player: Athlete, at: string) =>
  !player.condition.unavailableUntil || player.condition.unavailableUntil <= at
export const squadOf = (state: CareerState, teamId: string, at = state.at) => {
  const ids = new Set(state.squads
    .filter(value => value.teamId === teamId && value.startsAt <= at && (!value.endsAt || value.endsAt > at))
    .map(value => value.athleteId))
  return state.athletes.filter(player => ids.has(player.id))
}

export const positionLabels: Record<Position, string> = {
  Goalkeeper: '门将', FullBack: '边后卫', CentreBack: '中后卫', DefensiveMidfield: '后腰',
  CentralMidfield: '中前卫', AttackingMidfield: '前腰', Winger: '边锋', Striker: '中锋',
}

export function defaultLineup(tactic: Tactic, roster: Athlete[], at: string): Lineup {
  const remaining = roster.filter(player => isAvailable(player, at))
  const starters: Lineup['starters'] = []
  for (const slot of tactic.formation.slots) {
    const player = remaining.find(a => a.profile.positions.some(p => p.position === slot.position)) ?? remaining[0]
    if (!player) break
    starters.push({ slotId: slot.id, athleteId: player.id })
    remaining.splice(remaining.indexOf(player), 1)
  }
  return { starters, substitutes: remaining.slice(0, 12).map(player => player.id) }
}

export const trainingLabel = (content: TrainingContent) => 'Foundation' in content ? ({
  Recovery: '恢复训练', Conditioning: '体能训练', Technique: '技术训练',
})[content.Foundation.exercise] : ({
  BuildUp: '后场出球', Overlap: '边路套上', CoverTransition: '丢球后补位',
})[content.Tactical.exercise]

export function eventLabel(action: MatchAction, athletes: Athlete[], state: CareerState): string {
  if ('Goal' in action) return playerName(athletes, action.Goal.athleteId) + ' 进球'
  if ('TeamGoal' in action) return teamName(state, action.TeamGoal.teamId) + ' 进球'
  if ('Pressure' in action) return playerName(athletes, action.Pressure.presser) + ' 上抢 ' + playerName(athletes, action.Pressure.target)
  if ('Recovery' in action) return playerName(athletes, action.Recovery.athleteId) + ' 夺回球权'
  if ('Progression' in action) return playerName(athletes, action.Progression.passer) + ' 传给 ' + playerName(athletes, action.Progression.receiver)
  if ('Shot' in action) return playerName(athletes, action.Shot.athleteId) + ' 射门'
  if ('Pass' in action) return playerName(athletes, action.Pass.passer) + ' 出球'
  if ('Stop' in action) return playerName(athletes, action.Stop.athleteId) + ' 停球'
  if ('Carry' in action) return playerName(athletes, action.Carry.athleteId) + ' 带球'
  if ('Shoot' in action) return playerName(athletes, action.Shoot.athleteId) + ' 射门'
  if ('Kickoff' in action) return teamName(state, action.Kickoff.teamId) + ' 开球'
  if ('HalfTime' in action) return '上半场结束'
  if ('Substitution' in action) return teamName(state, action.Substitution.teamId) + ' 换上 ' + action.Substitution.incoming.map(id => playerName(athletes, id)).join('、')
  if ('PlanApplied' in action) return teamName(state, action.PlanApplied.teamId) + ' 调整战术'
  return '比赛结束'
}

export function compareMatchClocks(a: MatchClock, b: MatchClock): number {
  return a.minute - b.minute || (a.second ?? 0) - (b.second ?? 0) || a.sequence - b.sequence
}

export function matchClockLabel(clock: MatchClock): string {
  return clock.second == null ? clock.minute + '′' : clock.minute + ':' + String(clock.second).padStart(2, '0')
}

export interface PitchMarker {
  id: string; label: string; number: number; point: PitchPoint; side: 'home' | 'away'
}

export function formationMarkers(tactic: Tactic, lineup: Lineup, roster: Athlete[], phase: 'inPossession' | 'outOfPossession'): PitchMarker[] {
  return lineup.starters.flatMap(entry => {
    const slot = tactic.formation.slots.find(value => value.id === entry.slotId)
    if (!slot) return []
    return [{
      id: entry.athleteId, label: playerName(roster, entry.athleteId),
      number: roster.findIndex(player => player.id === entry.athleteId) + 1, point: slot[phase], side: 'home' as const,
    }]
  })
}
export function replayMarkers(frame: MatchFrame, plans: MatchPlan[], roster: Athlete[]): PitchMarker[] {
  const home = plans[frame.homePlan]?.lineup.starters ?? []
  const away = plans[frame.awayPlan]?.lineup.starters ?? []
  return frame.players.map(player => {
    const index = home.findIndex(entry => entry.athleteId === player.athleteId)
    return {
      id: player.athleteId, label: playerName(roster, player.athleteId), point: player.point,
      number: index >= 0 ? index + 1 : away.findIndex(entry => entry.athleteId === player.athleteId) + 1,
      side: index >= 0 ? 'home' : 'away',
    }
  })
}
