import type { Formation } from '@/objects/matches/tactics/Formation'
import type { TacticId } from '@/objects/matches/tactics/TacticId'
import type { TeamInstructions } from '@/objects/matches/tactics/TeamInstructions'

export interface Tactic {
  id: TacticId
  version: number
  formation: Formation
  instructions: TeamInstructions
}
