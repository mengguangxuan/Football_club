import type { Run } from '@/layouts/useWorldWrite'

export interface ConversationActions {
  athleteId: string
  team: string
  busy: boolean
  run: Run
}
