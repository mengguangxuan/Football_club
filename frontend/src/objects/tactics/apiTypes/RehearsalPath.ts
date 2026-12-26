import type { AthleteId } from '@/objects/athlete/athlete/AthleteId'
import type { Instruction } from '../directives/CoachTactic'
import type { FormationPoint } from '../FormationPoint'
import type { RuleRef } from './TacticPreview'

export interface RehearsalPath {
  player: AthleteId
  instruction: Instruction
  sources: RuleRef[]
  start: FormationPoint
  via: FormationPoint
  end: FormationPoint
  startMs: number
  endMs: number
}
