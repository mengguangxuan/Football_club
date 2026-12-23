import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import { useState } from 'react'
import { defaultLineup } from '@/ui/career/players'

export function useLineupDraft() {
  const [draft, set] = useState<{ key: string; lineup: Lineup }>()
  return (team: string, game: Match | undefined, roster: Athlete[], available: string[], tactic: Tactic) => {
    const key = JSON.stringify([team, game?.id, tactic.id, tactic.version, [...available].sort()])
    return {
      lineup: draft?.key === key ? draft.lineup : defaultLineup(tactic, roster, available),
      change: (lineup: Lineup) => set({ key, lineup }),
    }
  }
}
