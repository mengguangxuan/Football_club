import type { PracticeReplay } from '@/objects/matches/apiTypes/PracticeReplay'
import type { SituationPreview } from './SituationPreview'

export interface TacticRehearsal {
  situation: SituationPreview
  replay: PracticeReplay
}
