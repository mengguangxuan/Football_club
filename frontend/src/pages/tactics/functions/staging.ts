import type { Board } from '@/objects/tactics/apiTypes/Board'
import type { Scene } from '@/objects/tactics/apiTypes/Scene'
import type { RehearsalSetup } from '@/objects/tactics/apiTypes/RehearsalSetup'
import type { RehearsalVelocity } from '@/objects/tactics/apiTypes/RehearsalVelocity'
import type { PracticeFrame } from '@/objects/matches/apiTypes/PracticeFrame'
import type { Formation } from '@/objects/tactics/Formation'
import type { FormationPoint as Point } from '@/objects/tactics/FormationPoint'
import { holderOf } from './rehearsal'
import { boundedPoint } from './formation'

export interface Placement {
  formation: Formation
  scene: Scene
  opponents: Point[]
  opponentHolder: number | null
  velocities?: RehearsalVelocity[]
}

export type Marker = { side: 0 | 1; index: number }
export type StageEdit =
  | { kind: 'move'; marker: Marker; point: Point }
  | { kind: 'holder'; marker: Marker }
  | { kind: 'advance' }
  | { kind: 'reset' }

export function ballLane(p: Point) {
  return p.y * 3 < 100 ? 'Left' : p.y * 3 > 200 ? 'Right' : 'Centre'
}

export function advance(formation: Formation): Formation {
  const shift = Math.max(0, 80 - Math.max(...formation.slots.map((s) => s.point.x)))
  return { slots: formation.slots.map((s) => s.position === 'Goalkeeper' ? s :
    { ...s, point: boundedPoint(s.point.x + shift, s.point.y, 100) }) }
}

export function playerIds(board: Board) {
  return board.draft.formation.slots.map((s) => board.assignments.find((p) => p.slotId === s.id)?.athleteId ?? '')
}

function inLane(p: Point, lane: Scene['ballLane']) {
  return !lane || lane === ballLane(p) ? p : { ...p, y: { Left: 18, Centre: 50, Right: 82 }[lane] }
}

export function defaultScene(board: Board): Scene {
  const ids = playerIds(board)
  const slots = board.draft.formation.slots
  const mid = slots.findIndex((s) => s.position === 'DefensiveMidfield' || s.position === 'CentralMidfield')
  const id = ids[mid] || ids.find(Boolean)
  return { score: 'Level', ballLane: null, distances: [],
    possession: { Ours: { phase: 'Transition', holder: id ? { Player: { id } } : { Unknown: {} } } } }
}

// Only arrange the practice opposition at kick-off. All subsequent movement comes from GRF.
function opposition(shape: Formation, occupied: Point[]) {
  const depth = { Goalkeeper: 97, CentreBack: 82, FullBack: 79, DefensiveMidfield: 71,
    CentralMidfield: 64, AttackingMidfield: 61, Winger: 57, Striker: 56 }
  const push = Math.min(10, Math.max(0, Math.max(...occupied.map((p) => p.x)) - 50) / 3)
  const taken = occupied.slice()
  return shape.slots.map(({ point, position }) => {
    const x = position === 'Goalkeeper' ? 97 : depth[position] + push
    const y = 100 - point.y
    const free = [0, -8, 8, -16, 16, -24, 24, -32, 32].map((d) => y + d).find((v) =>
      v >= 0 && v <= 100 && taken.every((p) => Math.hypot(p.x - x, p.y - v) >= 6))
    const spot = boundedPoint(x, free ?? y, 100)
    taken.push(spot)
    return spot
  })
}

export function initialStage(board: Board, scene: Scene, saved?: Omit<Placement, 'scene'>): Placement {
  const shape = saved?.formation ?? board.draft.formation
  const id = holderOf(scene)
  const holder = id ? playerIds(board).indexOf(id) : -1
  const formation = { slots: shape.slots.map((s, i) =>
    i === holder ? { ...s, point: inLane(s.point, scene.ballLane) } : s) }
  const rival = 'Theirs' in scene.possession && scene.possession.Theirs.confirmedHolder
  const opponentHolder = rival ? saved?.opponentHolder ?? shape.slots.findIndex((s) => s.position === 'CentralMidfield') : null
  const index = opponentHolder === -1 ? shape.slots.findIndex((s) => s.position !== 'Goalkeeper') : opponentHolder
  const opponents = saved?.opponents.slice() ?? opposition(shape, formation.slots.map((s) => s.point))
  if (index != null) opponents[index] = inLane(opponents[index], scene.ballLane)
  const ball = index != null ? opponents[index] : formation.slots[holder]?.point
  if (ball) scene = { ...scene, ballLane: ballLane(ball) }
  return { scene, formation, opponents, opponentHolder: index, velocities: saved?.velocities }
}

export function setupFor(s: Placement, useDirectives: boolean): RehearsalSetup {
  const spot = (point: Point, i: number) => ({ point, velocity: s.velocities?.[i] })
  return { players: s.formation.slots.map((p,i) => spot(p.point, i)), opponents: s.opponents.map((p,i) => spot(p, i + 11)),
    opponentHolder: s.opponentHolder, seed: 42, useDirectives }
}

export function initialFrame(stage: Placement, ids: string[]): PracticeFrame {
  const players = stage.formation.slots.map((s) => s.point)
  const id = holderOf(stage.scene)
  const holder = stage.opponentHolder ?? (id ? ids.indexOf(id) : -1)
  const owner = holder < 0 ? -1 : stage.opponentHolder == null ? 0 : 1
  return { ms: 0, players, opponents: stage.opponents, owner, holder, height: .11,
    ball: (owner === 1 ? stage.opponents : players)[holder] ?? { x: 50, y: 50 } }
}

// Interpolate only between consecutive engine samples, retaining the last observed possession.
export function frameAt(frames: PracticeFrame[], time: number): PracticeFrame {
  const next = frames.findIndex((f) => f.ms >= time)
  if (next < 0) return frames[frames.length - 1]
  const b = frames[next]
  if (next === 0 || time === b.ms) return b
  const a = frames[next - 1]
  const f = (time - a.ms) / (b.ms - a.ms)
  const blend = (p: Point, q: Point) => ({ x: p.x + f * (q.x - p.x), y: p.y + f * (q.y - p.y) })
  return { ...a, ms: time, ball: blend(a.ball, b.ball), height: a.height + f * (b.height - a.height),
    players: a.players.map((p,i) => blend(p,b.players[i])), opponents: a.opponents.map((p,i) => blend(p,b.opponents[i])) }
}

export function stageEdit(board: Board, start: Placement, frames: PracticeFrame[], time: number, edit: StageEdit): Placement {
  const ids = playerIds(board)
  const frame = frameAt(frames, time)
  const reset = edit.kind === 'reset' || edit.kind === 'advance'
  const opening = edit.kind === 'advance' ? { ...board, draft: { ...board.draft, formation: advance(board.draft.formation) } } : board
  const base = reset ? initialStage(opening, { ...start.scene, ballLane: null }) : start
  const formation = base.formation
  const players = reset ? formation.slots.map((s) => s.point) : frame.players.slice()
  const opponents = reset ? base.opponents.slice() : frame.opponents.slice()
  const previous = frameAt(frames, Math.max(0, time - 100))
  const before = [...previous.players, ...previous.opponents]
  const velocities = reset ? undefined : time < 100 ? start.velocities?.slice() :
    [...players, ...opponents].map((p, i) => {
      const x = (p.x - before[i].x) * 11, y = (p.y - before[i].y) * 7.2
      const scale = Math.min(1, 8 / (Math.hypot(x, y) || 1))
      return { x: x * scale, y: y * scale }
    })
  if (edit.kind === 'move') {
    const { side, index } = edit.marker
    const line = side ? opponents : players
    line[index] = edit.point
    if (velocities) velocities[side * 11 + index] = { x: 0, y: 0 }
  }
  const owner = edit.kind === 'holder' ? edit.marker.side : reset ? initialFrame(base, ids).owner : frame.owner
  const holder = edit.kind === 'holder' ? edit.marker.index : reset ? initialFrame(base, ids).holder : frame.holder
  const current = start.scene.possession
  const phase = ('Ours' in current ? current.Ours.phase : 'Theirs' in current ? current.Theirs.phase : null) ?? 'Transition'
  const possession = owner === 1 ? { Theirs: { phase, confirmedHolder: true } }
    : owner === 0 ? { Ours: { phase, holder: { Player: { id: ids[holder] } } } } : { Unknown: {} }
  const clamp = (p: Point) => ({ x: Math.max(0, Math.min(100, p.x)), y: Math.max(0, Math.min(100, p.y)) })
  const ball = (owner === 1 ? opponents : players)[holder]
  return { formation: { slots: formation.slots.map((s, i) => ({ ...s, point: clamp(players[i]) })) },
    opponents: opponents.map(clamp), opponentHolder: owner === 1 ? holder : null, velocities,
    scene: { ...start.scene, possession, ballLane: ball ? ballLane(ball) : null,
      distances: ball ? players.flatMap((p, i) => ids[i] ? [{ player: ids[i], metres:
        Math.round(Math.hypot((p.x-ball.x)*1.1,(p.y-ball.y)*.72) * 100) / 100 }] : []) : [] } }
}
