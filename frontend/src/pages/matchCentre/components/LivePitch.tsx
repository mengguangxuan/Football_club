import { useMemo, useState } from 'react'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { Pitch } from '@/ui/pitch/Pitch'
import { playerName } from '@/ui/career/players'
import { positionAt } from '../functions/watch'

export function LivePitch({
  frames,
  ms,
  detail,
  home,
}: {
  frames: MatchFrame[]
  ms: number
  detail: DetailedMatch
  home: string
}) {
  const [labels, show] = useState(false)
  const people = useMemo(() => {
    const lineup = detail.openingPlans.find((p) => p.teamId === home)!.lineup
    const ids = new Set([...lineup.starters.map((s) => s.athleteId), ...lineup.substitutes])
    return new Map(
      detail.participants.map(({ id }, i) => [
        id,
        {
          id,
          label: playerName(detail.participants, id),
          number: i + 1,
          side: ids.has(id) ? ('home' as const) : ('away' as const),
        },
      ]),
    )
  }, [detail, home])
  const frame = positionAt(frames, ms)
  if (!frame) return null
  return (
    <>
      <Pitch
        labels={labels}
        ball={frame.ball}
        markers={frame.players.map((p) => ({ ...people.get(p.athleteId)!, point: p.point }))}
      />
      <label className="text-xs text-muted">
        <input type="checkbox" checked={labels} onChange={(e) => show(e.target.checked)} /> 显示球员姓名
      </label>
    </>
  )
}
