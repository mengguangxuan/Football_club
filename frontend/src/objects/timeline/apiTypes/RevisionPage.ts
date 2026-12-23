import type { CareerId } from '@/objects/career/career/CareerId'
import type { RevisionEntry } from '@/objects/timeline/apiTypes/RevisionEntry'

export interface RevisionPage {
  worldId: CareerId
  throughRevision: number
  entries: RevisionEntry[]
  nextAfter: number | null
}
