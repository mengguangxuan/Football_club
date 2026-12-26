import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import { useEffect, useMemo, useState } from 'react'
import { clockText } from '../functions/watch'
import { goalBetween } from '../functions/scoring'
import { useScoring } from './Scoring'
import { Pitch } from '@/ui/pitch/Pitch'
import { matchMarkers } from '@/ui/pitch/matchMarkers'

export function Playback({
  frames,
  detail,
  outcomes,
  home,
}: {
  frames: MatchFrame[]
  detail: DetailedMatch
  outcomes?: Map<string, string>
  home: string
}) {
  const [index, set] = useState(Math.max(0, frames.length - 1)),
    [playing, play] = useState(false)
  const frame = frames[index]
  useEffect(() => {
    if (!playing) return
    if (index >= frames.length - 1) {
      play(false)
      return
    }
    const ms = frames[index].clock.matchTimeMs
    const from = Math.max(ms - 1100, frames[index - 1]?.clock.matchTimeMs ?? -1)
    const timer = setTimeout(() => set((i) => i + 1), goalBetween(detail, from, ms) ? 1800 : 100)
    return () => clearTimeout(timer)
  }, [index, playing, frames, detail])
  const people = useMemo(() => matchMarkers(detail, home), [detail, home])
  const ms = frame?.clock.matchTimeMs ?? 0
  const { score, notice, impact } = useScoring(detail, home, ms, frames, outcomes)
  if (!frame) return <p>暂无回放。只有开启记录后推进的片段可播放。</p>
  return (
    <section className="space-y-3">
      <div className="flex items-center justify-between text-sm font-bold tabular-nums">
        <span>回放 · {clockText(ms)}</span>
        <span>主队　{score}　客队</span>
      </div>
      <div className="relative">
        <Pitch labels={false} impact={impact} ball={frame.ball}
          markers={frame.players.map((p) => ({ ...people.get(p.athleteId)!, point: p.point }))} />
        {notice}
      </div>
      <div className="flex items-center gap-3">
        <button
          className="secondary"
          onClick={() => {
            if (index === frames.length - 1) set(0)
            play(!playing)
          }}
        >
          {playing ? '暂停' : '播放'}
        </button>
        <input
          className="min-w-0 flex-1"
          type="range"
          aria-label="回放进度"
          value={index}
          min={0}
          max={frames.length - 1}
          onChange={(e) => set(Number(e.target.value))}
        />
        {clockText(frames[frames.length - 1].clock.matchTimeMs)}
      </div>
      <div className="flex flex-wrap gap-2">
        {detail.events.map(({ clock, fact }) => {
          if (!('Goal' in fact)) return null
          const goal = clock.matchTimeMs
          const at = frames.findIndex(f => f.clock.matchTimeMs >= goal && f.clock.matchTimeMs - goal < 1100)
          let start = at
          while (start > 0 && goal - frames[start - 1].clock.matchTimeMs < 6000 &&
            frames[start].clock.matchTimeMs - frames[start - 1].clock.matchTimeMs < 1100) start--
          return <button key={clock.sequence} className="secondary text-xs" disabled={at < 0}
            onClick={() => { set(start); play(true) }}>
            {clockText(goal)} {fact.Goal.teamId === home ? '主队' : '客队'}进球 · {at < 0 ? '未录制' : '回看'}
          </button>
        })}
      </div>
    </section>
  )
}
