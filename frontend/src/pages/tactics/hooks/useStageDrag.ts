import { useRef, useState, type KeyboardEvent, type PointerEvent } from 'react'
import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import { boundedPoint, dragPoint } from '../functions/formation'
import type { Marker, StageEdit } from '../functions/staging'

type Grab = {
  pointer: number
  marker: Marker
  start: FormationPoint
  left: number
  top: number
  width: number
  height: number
}

type Target = { marker: Marker; point: FormationPoint }

export function useStageDrag(edit: (action: StageEdit) => void, enabled: boolean,
  nearest: (x: number, y: number) => Target) {
  const drag = useRef<Grab | null>(null)
  const [live, setLive] = useState<{ marker: Marker; point: FormationPoint } | null>(null)
  function move(marker: Marker, point: FormationPoint) {
    edit({ kind: 'move', marker, point })
  }
  function pick(marker: Marker) {
    edit({ kind: 'holder', marker })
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
        // Transparent hit areas may overlap. Grab the nearest centre, independent of SVG paint order.
        const cursor = new DOMPoint(e.clientX, e.clientY).matrixTransform(matrix.inverse())
        const target = nearest(cursor.x, cursor.y)
        drag.current = { pointer: e.pointerId, marker: target.marker, start: target.point, left: e.clientX, top: e.clientY,
          width: matrix.a * 640, height: matrix.d * 546 }
      },
      onPointerMove(e: PointerEvent<SVGGElement>) {
        const g = drag.current
        if (!g || g.pointer !== e.pointerId) return
        const point = location(e, g)
        setLive(point && { marker: g.marker, point })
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
