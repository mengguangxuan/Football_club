import type { ClubLeague } from '@/objects/accounts/ClubLeague'
import type { TeamBoard } from '@/objects/squad/team/TeamBoard'
import type { TeamId } from '@/objects/squad/team/TeamId'

export interface Team {
  id: TeamId
  name: string
  board?: TeamBoard
  marketLeague?: ClubLeague
}
