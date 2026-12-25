import { useRef, type KeyboardEvent, type PointerEvent } from 'react'
import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import type { FormationSlot } from '@/objects/tactics/FormationSlot'
import type { Scene } from '@/objects/tactics/apiTypes/Scene'
import { positionLabels } from '@/ui/career/players'
import { boundedPoint, dragPoint } from '../functions/formation'

interface BoardProps {
  slots: FormationSlot[]
  names: Map<string, string>
  selected: string
  depth: 50 | 100
  disabled: boolean
  select: (id: string) => void
}

type Props = BoardProps & (
  | { move: (id: string, point: FormationPoint) => void; preview?: never }
  | { move?: never; preview: {
      lane: Scene['ballLane']
      holder?: string
      advice: Map<string, string[]>
    } }
)

type Drag = {
  pointer: number
  id: string
  start: FormationPoint
  left: number
  top: number
  bounds: DOMRect
}

export function FormationBoard({ slots, names, selected, depth, disabled, select, move, preview }: Props) {
  const lines = useRef<HTMLDivElement>(null)
  const drag = useRef<Drag | null>(null)
  function start(e: PointerEvent<HTMLButtonElement>, id: string, point: FormationPoint) {
    if (!lines.current || e.button !== 0 || !e.isPrimary || drag.current) return
    e.currentTarget.setPointerCapture(e.pointerId)
    drag.current = { pointer: e.pointerId, id, start: point, left: e.clientX, top: e.clientY,
      bounds: lines.current.getBoundingClientRect() }
    select(id)
  }
  function slide(e: PointerEvent<HTMLButtonElement>) {
    const d = drag.current
    if (!d || d.pointer !== e.pointerId || disabled || !move) return
    move(d.id, dragPoint(d.start, e.clientX - d.left, e.clientY - d.top, d.bounds, depth))
  }
  function finish(e: PointerEvent<HTMLButtonElement>, cancel = false) {
    const d = drag.current
    if (d?.pointer !== e.pointerId) return
    drag.current = null
    if (cancel) move?.(d.id, d.start)
  }
  function nudge(e: KeyboardEvent<HTMLButtonElement>, id: string, point: FormationPoint) {
    const step = e.shiftKey ? 5 : 1
    const dx = e.key === 'ArrowUp' ? step : e.key === 'ArrowDown' ? -step : 0
    const dy = e.key === 'ArrowLeft' ? -step : e.key === 'ArrowRight' ? step : 0
    if (move && (dx || dy)) {
      e.preventDefault()
      select(id)
      move(id, boundedPoint(point.x + dx, point.y + dy, depth))
    }
  }
  return (
    <div className="pitch-turf relative isolate h-[clamp(370px,51vh,560px)] overflow-hidden rounded-xl border border-white/15 select-none">
      <div className="pointer-events-none absolute inset-0 bg-[repeating-linear-gradient(0deg,#ffffff08_0%,#ffffff08_10%,transparent_10%,transparent_20%)]" />
      <div className="absolute inset-x-[7%] top-7 bottom-11 border border-white/40" ref={lines} aria-label="阵型站位">
        {preview?.lane && (
          <div aria-hidden className="pointer-events-none absolute inset-y-0 w-1/3 border-x border-sky-200/35 bg-sky-200/15"
            style={{ left: { Left: '0%', Centre: '33.333%', Right: '66.667%' }[preview.lane] }} />
        )}
        <svg aria-hidden="true" className="pointer-events-none absolute inset-0 size-full text-white/40" viewBox={depth === 50 ? '0 50 100 50' : '0 0 100 100'} preserveAspectRatio="none" fill="none" stroke="currentColor">
          <path vectorEffect="non-scaling-stroke" d="M0 50H100 M20 100V84H80V100 M37 100V95H63V100 M39 84Q50 76 61 84 M20 0V16H80V0 M37 0V5H63V0 M39 16Q50 24 61 16" />
          <ellipse vectorEffect="non-scaling-stroke" cx="50" cy="50" rx="13.5" ry="8.7" />
        </svg>
        {slots.map(({ id, point, position }) => {
          const name = names.get(id)
          const advice = preview?.advice.get(id) ?? []
          const active = preview ? advice.length > 0 : selected === id
          const holder = preview?.holder === id
          const safe = boundedPoint(point.x || 0, point.y || 0, depth)
          const role = positionLabels[position]
          return (
            <button key={id} type="button" aria-pressed={selected === id} disabled={disabled || (!!preview && !name)}
              title={[name ?? id, role, ...advice].join(' · ')}
              aria-label={[name ?? id, role, holder && '持球', ...advice].filter(Boolean).join(' · ')}
              onClick={() => select(id)}
              onPointerDown={preview ? undefined : (e) => start(e, id, safe)}
              onPointerMove={slide} onPointerUp={(e) => finish(e)}
              onPointerCancel={(e) => finish(e, true)} onLostPointerCapture={(e) => finish(e, true)}
              onKeyDown={preview ? undefined : (e) => nudge(e, id, safe)}
              className={'absolute grid h-9 min-w-10 -translate-1/2 place-items-center rounded-full px-2 text-xs font-bold whitespace-nowrap shadow-md ring-2 hover:z-20 focus-visible:z-20 ' +
                (preview ? (selected === id ? 'outline-2 outline-offset-4 outline-sky-200 ' : '') : 'touch-none enabled:cursor-grab enabled:active:cursor-grabbing ') +
                (active ? 'z-10 bg-accent text-ink ring-white' : 'bg-slate-50 text-ink ring-black/20 hover:bg-lime-100')}
              style={{ left: safe.y + '%', top: (1 - safe.x / depth) * 100 + '%' }}>
              {advice[0] ?? role}{advice.length > 1 && ' +' + (advice.length - 1)}
              {holder && <span aria-hidden className="pointer-events-none absolute -top-2 -right-2 grid size-5 place-items-center rounded-full bg-white text-sm leading-none ring-2 ring-ink">⚽</span>}
              {name && <span className={'pointer-events-none absolute top-full mt-1 max-w-[68px] truncate rounded bg-[#0b241f]/95 px-1 py-0.5 text-[11px] leading-tight font-medium sm:max-w-[110px] sm:text-xs ' +
                (safe.y < 6 ? 'left-1 ' : safe.y > 94 ? 'right-1 ' : '') +
                (active ? 'text-accent' : 'text-white')}>{name}</span>}
            </button>
          )
        })}
      </div>
    </div>
  )
}
