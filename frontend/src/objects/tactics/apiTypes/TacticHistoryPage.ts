import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { TacticVersionInfo } from './TacticVersionInfo'

export interface TacticHistoryPage {
  at: ReadAt
  entries: TacticVersionInfo[]
  nextBeforeVersion: number | null
}
