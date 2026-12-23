import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import type { PitchPoint } from '@/objects/matches/matchplay/field/PitchPoint'

export function clockText(ms: number) {
  return [Math.floor(ms / 60000), Math.floor(ms / 1000) % 60].map((n) => String(n).padStart(2, '0')).join(':')
}

// Follow actual sampled positions, matching players by ID across lineup changes.
export function positionAt(frames: MatchFrame[], ms: number) {
  const i = frames.findIndex((f) => f.clock.matchTimeMs > ms)
  if (i < 0) return frames.at(-1)
  if (i === 0) return frames[0]
  const a = frames[i - 1],
    b = frames[i]
  const fraction = (ms - a.clock.matchTimeMs) / (b.clock.matchTimeMs - a.clock.matchTimeMs)
  const mix = (x: PitchPoint, y: PitchPoint) => ({
    x: x.x + fraction * (y.x - x.x),
    y: x.y + fraction * (y.y - x.y),
  })
  const targets = new Map(b.players.map((p) => [p.athleteId, p.point]))
  return {
    ball: mix(a.ball, b.ball),
    players: a.players.map(({ athleteId, point }) => ({
      athleteId,
      point: mix(point, targets.get(athleteId) ?? point),
    })),
  }
}
