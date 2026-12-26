import { useMemo, useState } from 'react'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { Pitch } from '@/ui/pitch/Pitch'
import { matchMarkers } from '@/ui/pitch/matchMarkers'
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
  const people = useMemo(() => matchMarkers(detail, home), [detail, home])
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
