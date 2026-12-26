import { useRef, useState, type KeyboardEvent, type PointerEvent } from 'react'
import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import { boundedPoint, dragPoint } from '../functions/formation'
import type { StageEdit } from '../functions/staging'

type Marker = { slotId: string; player: string } | null
type Grab = {
  pointer: number
  marker: Marker
  start: FormationPoint
  left: number
  top: number
  width: number
  height: number
}

export function useStageDrag(edit: (action: StageEdit) => void, enabled: boolean, ours: boolean) {
  const drag = useRef<Grab | null>(null)
  const [live, setLive] = useState<{ slotId?: string; point: FormationPoint } | null>(null)
  function move(marker: Marker, point: FormationPoint) {
    edit(marker ? { kind: 'player', slotId: marker.slotId, point } : { kind: 'opponent', point })
  }
  function pick(marker: Marker) {
    if (marker && ours) edit({ kind: 'holder', id: marker.player })
  }
  function location(e: PointerEvent<SVGGElement>, g: Grab) {
    const dx = e.clientX - g.left, dy = e.clientY - g.top
    return Math.hypot(dx, dy) < 3 ? null : dragPoint(g.start, dx, dy, g, 100)
  }
  function end(e: PointerEvent<SVGGElement>, cancel = false) {
    const g = drag.current
    if (!g || g.pointer !== e.pointerId) return
    drag.current = null
    setLive(null)
    if (cancel || !enabled) return
    const point = location(e, g)
    if (point) move(g.marker, point)
    else pick(g.marker)
  }
  function bind(marker: Marker, pos: FormationPoint) {
    if (!enabled) return {}
    return {
      role: 'button', tabIndex: 0, className: 'touch-none cursor-grab select-none active:cursor-grabbing',
      onPointerDown(e: PointerEvent<SVGGElement>) {
        const matrix = e.currentTarget.ownerSVGElement?.getScreenCTM()
        if (e.button !== 0 || !e.isPrimary || drag.current || !matrix) return
        e.currentTarget.setPointerCapture(e.pointerId)
        drag.current = { pointer: e.pointerId, marker, start: pos, left: e.clientX, top: e.clientY,
          width: matrix.a * 640, height: matrix.d * 546 }
      },
      onPointerMove(e: PointerEvent<SVGGElement>) {
        const g = drag.current
        if (!g || g.pointer !== e.pointerId) return
        const point = location(e, g)
        setLive(point && { slotId: g.marker?.slotId, point })
      },
      onPointerUp: (e: PointerEvent<SVGGElement>) => end(e),
      onPointerCancel: (e: PointerEvent<SVGGElement>) => end(e, true),
      onLostPointerCapture: (e: PointerEvent<SVGGElement>) => end(e, true),
      onKeyDown(e: KeyboardEvent<SVGGElement>) {
        const step = e.shiftKey ? 5 : 1
        const dx = e.key === 'ArrowUp' ? step : e.key === 'ArrowDown' ? -step : 0
        const dy = e.key === 'ArrowRight' ? step : e.key === 'ArrowLeft' ? -step : 0
        if (!dx && !dy && e.key !== 'Enter' && e.key !== ' ') return
        e.preventDefault()
        if (dx || dy) move(marker, boundedPoint(pos.x + dx, pos.y + dy, 100))
        else pick(marker)
      },
    }
  }
  return { live, bind }
}
