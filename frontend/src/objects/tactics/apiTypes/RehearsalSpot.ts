import type { FormationPoint } from '../FormationPoint'
import type { RehearsalVelocity } from './RehearsalVelocity'

export interface RehearsalSpot {
  point: FormationPoint
  velocity?: RehearsalVelocity
}
