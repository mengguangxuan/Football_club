import type { BoardAmbition } from '@/objects/squad/team/BoardAmbition'
import type { ClubLeague } from '@/objects/accounts/ClubLeague'
export const leagueNames: Record<ClubLeague, string> = {
  PremierLeague: '英超',
  LaLiga: '西甲',
  SerieA: '意甲',
  Bundesliga: '德甲',
  Ligue1: '法甲',
}
export const ambitionNames: Record<BoardAmbition, string> = {
  AvoidRelegation: '保级',
  MidTable: '联赛中游',
  ChallengeForTitle: '争冠',
}
