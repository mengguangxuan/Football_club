import type { PracticeFrame } from './PracticeFrame'
import type { PracticeDecision } from './PracticeDecision'
import type { PracticeOutcome } from './PracticeOutcome'

export interface PracticeReplay {
  frames: PracticeFrame[]
  decisions: PracticeDecision[]
  outcome: PracticeOutcome
}
