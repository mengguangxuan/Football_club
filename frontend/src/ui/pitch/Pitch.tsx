import { GoalNet, type Impact } from './GoalNet'
import type { PitchPoint } from '@/objects/matches/matchplay/field/PitchPoint'
import type { ReactNode } from 'react'

export interface PitchMarker {
  id: string
  label: string
  number: number | undefined
  point: PitchPoint
  side: 'home' | 'away'
}

export function Pitch({
  markers,
  ball,
  labels = true,
  animate = false,
  overlay,
  impact,
}: {
  markers: PitchMarker[]
  ball?: PitchPoint
  labels?: boolean
  animate?: boolean
  overlay?: ReactNode
  impact?: Impact
}) {
  const movement = animate ? 'motion-safe:transition-[left,top] duration-200 ease-linear' : ''
  return (
    <div
      aria-label="二维球场"
      className="pitch-turf relative isolate aspect-[1.65] w-full min-w-0 overflow-hidden rounded-xl border border-white/15 sm:aspect-[1.95]"
    >
      <div className="pointer-events-none absolute inset-[7%] border border-[#d4efce]/45">
        {overlay}
        {ball && (['left', 'right'] as const).map(side => (
          <GoalNet key={side} side={side} impact={impact?.side === side ? impact : undefined} />
        ))}
        <div className="absolute inset-y-0 left-1/2 border-l border-[#d4efce]/45" />
        <div className="absolute top-1/2 left-1/2 aspect-square w-[17%] -translate-1/2 rounded-full border border-[#d4efce]/45" />
        <div className="absolute top-1/2 left-1/2 size-1 -translate-1/2 rounded-full bg-[#d4efce]/55" />
        {['left-0', 'right-0'].map((side) => (
          <div
            key={side}
            className={`absolute top-1/2 h-[52%] w-[17%] -translate-y-1/2 border border-[#d4efce]/45 ${side}`}
          >
            <div
              className={`absolute top-1/2 h-1/2 w-[37%] -translate-y-1/2 border border-[#d4efce]/45 ${side}`}
            />
          </div>
        ))}
        {markers.map((marker) => (
          <div
            className={'pointer-events-auto absolute z-10 -translate-1/2 hover:z-30 ' + movement}
            key={marker.id}
            style={{ left: marker.point.x + '%', top: marker.point.y + '%' }}
            title={marker.label + (marker.number ? ' · ' + marker.number + ' 号' : '')}
          >
            <div
              className={`grid size-4 place-items-center rounded-full text-[9px] leading-none font-extrabold tabular-nums ring-1 ring-black/40 sm:size-5 sm:text-[11px] ${marker.side === 'home' ? 'bg-accent text-ink' : 'bg-[#efad99] text-ink'}`}
            >
              {marker.number ?? '·'}
            </div>
            {labels && (
              <span className="absolute top-full left-1/2 mt-1 max-w-[78px] -translate-x-1/2 truncate rounded-sm bg-[#0d281e]/90 px-1 py-0.5 text-[11px] leading-none font-medium text-white sm:max-w-[112px] sm:text-xs">
                {marker.label}
              </span>
            )}
          </div>
        ))}
        {ball && (
          <span
            className={
              'absolute z-20 size-2.5 -translate-1/2 rounded-full bg-white shadow-[0_0_0_2px_#0d281e] ' +
              movement
            }
            style={{ left: ball.x + '%', top: ball.y + '%' }}
          />
        )}
      </div>
    </div>
  )
}
