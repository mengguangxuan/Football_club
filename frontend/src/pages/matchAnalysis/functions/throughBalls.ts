import { rows, type Row } from './readReport'
import { rate } from './metrics'

export function throughBalls(movement: Row, passer?: number) {
  if (movement.throughBallsRecorded !== true || !Array.isArray(movement.passes)) return
  const attempts = rows(movement.passes).filter(
    p => p.throughBall === true && (passer === undefined || p.passer === passer),
  )
  const completed = attempts.filter(p => p.result === 'Completed').length
  const unresolved = attempts.filter(p => p.result === 'Unresolved').length
  const targets = new Map<number, { attempts: number; received: number }>()
  for (const p of attempts) {
    if (typeof p.throughTarget !== 'number') continue
    const t = targets.get(p.throughTarget) ?? { attempts: 0, received: 0 }
    t.attempts++
    if (p.receiver === p.throughTarget && p.result === 'Completed') t.received++
    targets.set(p.throughTarget, t)
  }
  return {
    attempts, completed, unresolved, targets,
    success: rate(completed, attempts.length - completed - unresolved),
    shots: attempts.filter(p => p.keyPass).length,
    assists: attempts.filter(p => p.assist).length,
  }
}
