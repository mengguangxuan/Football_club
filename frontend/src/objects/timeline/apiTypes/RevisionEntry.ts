import type { CareerEvent } from '@/objects/career/career/CareerEvent'

export interface RevisionEntry {
  revision: number
  instant: string
  events: CareerEvent[]
}
