import type { BoardAmbition } from '@/objects/squad/team/BoardAmbition'
import type { ClubLeague } from '@/objects/accounts/ClubLeague'

export interface ClubEntry {
  id: string
  name: string
  league: ClubLeague
  ambition: BoardAmbition
}
