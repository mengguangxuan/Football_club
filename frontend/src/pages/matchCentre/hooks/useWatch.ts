import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import { useEffect, useState } from 'react'
import type { Match } from '@/objects/matches/matchplay/Match'
import { useCareer } from '@/layouts/career'
import { detailsOf, live } from '@/ui/career/matches'
import { useMatchCommands } from './useMatchCommands'

export interface Segment {
  id: string
  afterRevision: number
  from: number
  last?: MatchFrame
}

export function useWatch(id: string | undefined, game?: Match) {
  const { at, busy } = useCareer()
  const [segment, set] = useState<Segment>()
  const [speed, setSpeed] = useState(1)
  const detail = detailsOf(game)
  const { advance } = useMatchCommands(game?.id ?? '', detail, true)
  useEffect(() => set(undefined), [id])
  function stop() {
    set(undefined)
  }
  async function watch(last?: MatchFrame) {
    if (!game || !live(game) || !detail || busy) return
    const from = detail.clock.matchTimeMs
    const next = { id: game.id, afterRevision: at.revision, from, last }
    set(next)
    if (!(await advance(Math.min(5400000, from + 60000), true))) stop()
  }
  return { segment, speed, setSpeed, watch, stop }
}
