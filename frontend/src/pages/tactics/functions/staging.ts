import type { Board } from '@/objects/tactics/apiTypes/Board'
import type { Scene } from '@/objects/tactics/apiTypes/Scene'
import type { TacticRehearsal } from '@/objects/tactics/apiTypes/TacticRehearsal'
import type { Formation } from '@/objects/tactics/Formation'
import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import { holderOf, isPass, pointAt } from './rehearsal'
import { boundedPoint, updateSlot } from './formation'

export interface Placement {
  formation: Formation
  scene: Scene
  opponentBall: FormationPoint | null
}

export type StageEdit =
  | { kind: 'player'; slotId: string; point: FormationPoint }
  | { kind: 'opponent'; point: FormationPoint }
  | { kind: 'holder'; id: string }
  | { kind: 'advance' }
  | { kind: 'reset' }

export function ballLane(p: FormationPoint) {
  return p.y * 3 < 100 ? 'Left' : p.y * 3 > 200 ? 'Right' : 'Centre'
}

// Shift the existing shape as a unit. Leave room for a run beyond the front line.
export function advance(formation: Formation): Formation {
  const depth = Math.max(...formation.slots.map((s) => s.point.x))
  const shift = Math.max(0, 80 - depth)
  return { slots: formation.slots.map((s) => s.position === 'Goalkeeper' ? s :
    { ...s, point: boundedPoint(s.point.x + shift, s.point.y, 100) }) }
}

export function frameFormation(board: Board, scene: Scene, result: TacticRehearsal, time: number): Formation {
  const holder = holderOf(scene)
  const assigned = new Map(board.assignments.map((p) => [p.slotId, p.athleteId]))
  return { slots: board.draft.formation.slots.map((slot) => {
    const id = assigned.get(slot.id)
    const path = result.paths.find((line) => line.player === id)
    const point = path && !isPass(path) ? pointAt(path, time) : id === holder && result.ball ? result.ball : slot.point
    return { ...slot, point }
  }) }
}

// Freeze this frame as a new hypothetical board. A pass never assigns its recipient.
export function stageEdit(board: Board, scene: Scene, result: TacticRehearsal, time: number,
  opening: Formation, edit: StageEdit): Placement {
  let formation = frameFormation(board, scene, result, time)
  let possession = scene.possession
  let opponentBall = 'Theirs' in possession && possession.Theirs.confirmedHolder ? result.ball : null
  switch (edit.kind) {
    case 'player': formation = updateSlot(formation, edit.slotId, { point: edit.point }); break
    case 'opponent': opponentBall = edit.point; break
    case 'holder':
      if ('Ours' in possession) possession = { Ours: { ...possession.Ours, holder: { Player: { id: edit.id } } } }
      break
    case 'advance': formation = advance(opening); break
    case 'reset': formation = opening; opponentBall = null; break
  }
  const id = holderOf({ ...scene, possession })
  const players = new Map(board.assignments.map((s) => [s.slotId, s.athleteId]))
  const ball = opponentBall ?? formation.slots.find((s) => players.get(s.id) === id)?.point
  const needDistances = scene.distances.length || board.draft.entries.some((e) => e.rules.some(({ instruction: i }) =>
    ('Support' in i ? i.Support.when : 'Defend' in i ? i.Defend.when : null)?.self.within != null))
  const distances = ball && needDistances ? formation.slots.flatMap(({ id: slotId, point }) => {
    const player = players.get(slotId)
    if (!player || player === id) return []
    const metres = Math.hypot((point.x - ball.x) * 1.05, (point.y - ball.y) * .68)
    return [{ player, metres: Math.round(metres * 100) / 100 }]
  }) : scene.distances
  return { formation, opponentBall, scene: { ...scene, possession, ballLane: ball ? ballLane(ball) : scene.ballLane, distances } }
}
