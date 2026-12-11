import type { BoardAmbition } from '../../squad/objects/squad'

export interface Account { id: string; username: string; clubId: string | null }
export interface AccountSession { account: Account; token: string }
export type ClubLeague = 'PremierLeague' | 'LaLiga' | 'SerieA' | 'Bundesliga' | 'Ligue1'
export interface ClubOption { id: string; name: string; league: ClubLeague; ambition: BoardAmbition; available: boolean }

export const leagueNames: Record<ClubLeague, string> = {
  PremierLeague: '英超', LaLiga: '西甲', SerieA: '意甲', Bundesliga: '德甲', Ligue1: '法甲',
}
export const ambitionNames: Record<BoardAmbition, string> = {
  AvoidRelegation: '保级', MidTable: '联赛中游', ChallengeForTitle: '争冠',
}
