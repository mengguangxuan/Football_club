import type { CoachTactic } from './directives/CoachTactic'
import type { Formation } from '@/objects/tactics/Formation'
import type { TacticId } from '@/objects/tactics/TacticId'
import type { TeamInstructions } from '@/objects/tactics/TeamInstructions'

export interface Tactic {
  id: TacticId
  version: number
  formation: Formation
  instructions: TeamInstructions
  entries?: CoachTactic[]
}
