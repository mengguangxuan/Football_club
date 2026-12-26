import type { DropDeepHold } from './DropDeepHold'
import type { FormationPoint } from '../FormationPoint'
import type { RehearsalPath } from './RehearsalPath'
import type { SituationPreview } from './SituationPreview'

export interface TacticRehearsal {
  situation: SituationPreview
  ball: FormationPoint | null
  paths: RehearsalPath[]
  heldDrops: DropDeepHold[]
}
