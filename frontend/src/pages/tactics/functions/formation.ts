import type { Position } from '@/objects/athlete/athlete/Position'
import type { Formation } from '@/objects/tactics/Formation'
import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import type { FormationSlot } from '@/objects/tactics/FormationSlot'

export type Shape = '4-3-3' | '4-2-3-1'

type Spot = [Position, number, number]
const back: Spot[] = [
  ['Goalkeeper', 3, 50], ['FullBack', 21, 13], ['CentreBack', 18, 36],
  ['CentreBack', 18, 64], ['FullBack', 21, 87],
]
const shapes: Record<Shape, Spot[]> = {
  '4-3-3': [
    ...back, ['DefensiveMidfield', 29, 50], ['CentralMidfield', 36, 35], ['CentralMidfield', 36, 65],
    ['Winger', 43, 12], ['Winger', 43, 88], ['Striker', 49, 50],
  ],
  '4-2-3-1': [
    ...back, ['DefensiveMidfield', 28, 35], ['CentralMidfield', 28, 65], ['AttackingMidfield', 38, 50],
    ['Winger', 38, 13], ['Winger', 38, 87], ['Striker', 49, 50],
  ],
}

// Assign matching roles first, then move the nearest spare slot. Never reorder IDs or move a player to a different slot.
export function arrange(formation: Formation, shape: Shape): Formation {
  const assigned = new Map<string, FormationSlot>()
  const taken = new Set<Spot>()
  const candidates = shapes[shape].flatMap((spot) => formation.slots.map((slot) => ({
    spot, slot, sameRole: slot.position === spot[0],
    distance: Math.hypot((slot.point.x - spot[1]) * 2, slot.point.y - spot[2]),
  })))
  // Match closest pairs across both sides before filling gaps, so switching back keeps the two CMs on their own sides.
  candidates.sort((a, b) => Number(b.sameRole) - Number(a.sameRole) || a.distance - b.distance)
  for (const { spot, slot } of candidates) {
    if (assigned.has(slot.id) || taken.has(spot)) continue
    const [position, x, y] = spot
    taken.add(spot)
    assigned.set(slot.id, { ...slot, position, point: { x, y } })
  }
  return { slots: formation.slots.map((s) => assigned.get(s.id) ?? s) }
}

export function updateSlot(formation: Formation, id: string, patch: Partial<Pick<FormationSlot, 'point' | 'position'>>): Formation {
  return { slots: formation.slots.map((s) => s.id === id ? { ...s, ...patch } : s) }
}

export function boundedPoint(x: number, y: number, depth: number): FormationPoint {
  const clamp = (n: number, max: number) => Math.max(0, Math.min(max, Math.round(n * 10) / 10))
  return { x: clamp(x, depth), y: clamp(y, 100) }
}

// The attacking direction is up. Measure displacement from the initial grab inside the touchlines.
export function dragPoint(start: FormationPoint, dx: number, dy: number,
  bounds: { width: number; height: number }, depth: number): FormationPoint {
  return boundedPoint(start.x - dy * depth / bounds.height, start.y + dx * 100 / bounds.width, depth)
}
