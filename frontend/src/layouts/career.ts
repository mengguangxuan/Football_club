import type { ReadAt } from '@/objects/timeline/ReadAt'
import type { TeamId } from '@/objects/squad/team/TeamId'
import { createContext, useContext } from 'react'
import type { Run } from './useWorldWrite'
import type { useLineupDraft } from './useLineupDraft'

interface CareerAccess {
  at: ReadAt
  team: TeamId
  busy: boolean
  run: Run
  draft: ReturnType<typeof useLineupDraft>
}
export const CareerContext = createContext<CareerAccess | null>(null)
export function useCareer() {
  const value = useContext(CareerContext)
  if (!value) throw new Error('缺少生涯上下文')
  return value
}
export const read = ({ worldId, revision }: ReadAt) => ({ worldId, revision })
