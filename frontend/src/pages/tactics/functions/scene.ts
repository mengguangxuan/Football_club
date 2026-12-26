import type { OwnHolder, Scene } from '@/objects/tactics/apiTypes/Scene'
import type { Phase } from '@/objects/tactics/directives/CoachTactic'
import type { LineupAssignment } from '@/objects/matches/matchplay/lineup/LineupAssignment'

export interface Conditions {
  score: Scene['score']
  side: 'Ours' | 'Theirs' | 'Disputed' | 'Unknown'
  phase: Phase
  holder: OwnHolder
  confirmed: boolean | null
  lane: Scene['ballLane']
  distances: Record<string, string>
}

export const initialConditions: Conditions = {
  score: 'Level', side: 'Ours', phase: 'Transition', holder: { Unknown: {} },
  confirmed: true, lane: 'Centre', distances: {},
}

// An empty selection means the holder is unknown. In flight is a distinct, known state.
export function toScene(c: Conditions, starters: LineupAssignment[]): Scene | null {
  const distances: Scene['distances'] = []
  for (const { athleteId: player } of starters) {
    const raw = c.distances[player]?.trim()
    if (!raw) continue
    const metres = Number(raw)
    if (!/^([0-9]+([.][0-9]*)?|[.][0-9]+)$/.test(raw) || !Number.isFinite(metres)) return null
    distances.push({ player, metres })
  }
  const scene = { score: c.score, ballLane: c.lane, distances }
  const phase = c.phase
  switch (c.side) {
    case 'Disputed': return { ...scene, possession: { Disputed: {} } }
    case 'Unknown': return { ...scene, possession: { Unknown: {} } }
    case 'Theirs': return { ...scene, possession: { Theirs: { phase, confirmedHolder: c.confirmed } } }
    case 'Ours': {
      const holder = c.holder
      const missing = 'Player' in holder && !starters.some((s) => s.athleteId === holder.Player.id)
      return { ...scene, possession: { Ours: { phase, holder: missing ? { Unknown: {} } : holder } } }
    }
  }
}

export function fromScene(scene: Scene): Conditions {
  const { possession, ballLane: lane, score } = scene
  const distances = Object.fromEntries(scene.distances.map((d) => [d.player, String(d.metres)]))
  const base = { ...initialConditions, score, lane, distances }
  if ('Ours' in possession) return { ...base, side: 'Ours', ...possession.Ours }
  if ('Theirs' in possession)
    return { ...base, side: 'Theirs', phase: possession.Theirs.phase, confirmed: possession.Theirs.confirmedHolder }
  return { ...base, side: 'Disputed' in possession ? 'Disputed' : 'Unknown' }
}
