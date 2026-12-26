import type { FormationPoint } from '@/objects/tactics/FormationPoint'

export interface PracticeFrame {
  ms: number
  players: FormationPoint[]
  opponents: FormationPoint[]
  ball: FormationPoint
  height: number
  owner: number
  holder: number
}
