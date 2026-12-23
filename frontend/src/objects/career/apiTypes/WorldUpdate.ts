import type { CareerEvent } from '@/objects/career/career/CareerEvent'
import type { CareerId } from '@/objects/career/career/CareerId'

export interface WorldUpdate {
  worldId: CareerId
  revision: number
  events: CareerEvent[]
}
