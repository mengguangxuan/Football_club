import { useMemo, useState } from 'react'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { Pitch } from '@/ui/pitch/Pitch'
import { matchMarkers } from '@/ui/pitch/matchMarkers'
import { useScoring } from './Scoring'
import { positionAt } from '../functions/watch'

export function LivePitch({
  frames,
  from,
  ms,
  detail,
  home,
}: {
  frames: MatchFrame[]
  from?: number
  ms: number
  detail: DetailedMatch
  home: string
}) {
  const [labels, show] = useState(false)
  const people = useMemo(() => matchMarkers(detail, home), [detail, home])
  const { notice, impact } = useScoring(detail, home, ms, frames)
  const frame = positionAt(frames, ms)
  if (!frame) return null
  return (
    <>
      <div className="relative">
        <Pitch labels={labels} impact={from !== undefined && impact && impact.at > from ? impact : undefined} ball={frame.ball}
          markers={frame.players.map((p) => ({ ...people.get(p.athleteId)!, point: p.point }))} />
        {from !== undefined && (!impact || impact.at > from) && notice}
      </div>
      <label className="text-xs text-muted">
        <input type="checkbox" checked={labels} onChange={(e) => show(e.target.checked)} /> 显示球员姓名
      </label>
    </>
  )
}
