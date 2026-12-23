import type { CareerId } from '@/objects/career/career/CareerId'

export interface ReadAt {
  worldId: CareerId
  revision: number
  instant: string
}
