import type { SharedInterval } from '@/objects/matches/apiTypes/SharedInterval'

export interface SharedPlayingTime {
  sharedMs: number
  intervals: SharedInterval[]
  knownGames: number
  missingGames: number
  outsideSquad: number
}
