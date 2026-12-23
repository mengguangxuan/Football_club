import type { CareerId } from '@/objects/career/career/CareerId'

export interface WorldWrite {
  worldId: CareerId
  expectedRevision: number
  operationId: string
}
