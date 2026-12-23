import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import { useEffect, useState } from 'react'
import { Pitch } from '@/ui/pitch/Pitch'
import { playerName } from '@/ui/career/players'

export function Playback({
  frames,
  detail,
  home,
}: {
  frames: MatchFrame[]
  detail: DetailedMatch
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
    const timer = setTimeout(() => set((i) => i + 1), 100)
    return () => clearTimeout(timer)
  }, [index, playing, frames.length])
  if (!frame) return <p>暂无回放。只有开启记录后推进的片段可播放。</p>
  const lineup = detail.openingPlans.find((p) => p.teamId === home)!.lineup
  const ids = new Set([...lineup.starters.map((s) => s.athleteId), ...lineup.substitutes])
  return (
    <section className="space-y-3">
      <Pitch
        labels={false}
        ball={frame.ball}
        markers={frame.players.map(({ athleteId: id, point }) => ({
          id,
          point,
          side: ids.has(id) ? 'home' : 'away',
          number: detail.participants.findIndex((p) => p.id === id) + 1,
          label: playerName(detail.participants, id),
        }))}
      />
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
        {(frame.clock.matchTimeMs / 60000).toFixed(1)}′
      </div>
    </section>
  )
}
