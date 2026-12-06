import type { ReactNode } from 'react'
import type { PitchPoint } from '../../../apis/football/objects/match'
import type { PitchMarker } from '../functions/football'

const crests: Record<string, { glyph: string; color: string }> = {
  north: { glyph: 'N', color: '#b9e884' }, harbor: { glyph: 'H', color: '#f5aa89' },
  oldtown: { glyph: 'O', color: '#c0aff1' }, redbridge: { glyph: 'R', color: '#eca3a9' },
  'man-utd': { glyph: 'MU', color: '#ef969c' }, 'man-city': { glyph: 'MC', color: '#99cdf3' },
  arsenal: { glyph: 'A', color: '#f0a581' }, liverpool: { glyph: 'L', color: '#e98baa' },
  'real-madrid': { glyph: 'RM', color: '#e7deae' }, barcelona: { glyph: 'B', color: '#a7a9eb' },
  atletico: { glyph: 'AM', color: '#f09a91' }, athletic: { glyph: 'AB', color: '#f8c8a9' },
  inter: { glyph: 'I', color: '#89bbed' }, milan: { glyph: 'M', color: '#ef8b8a' },
  juventus: { glyph: 'J', color: '#e4e5e9' }, napoli: { glyph: 'N', color: '#a4d6ed' },
  bayern: { glyph: 'B', color: '#f0a1a5' }, dortmund: { glyph: 'D', color: '#f0d580' },
  leverkusen: { glyph: 'L', color: '#e491a7' }, leipzig: { glyph: 'RB', color: '#edc3bc' },
  psg: { glyph: 'P', color: '#9fb6ea' }, marseille: { glyph: 'OM', color: '#addbea' },
  lyon: { glyph: 'OL', color: '#c1b9eb' }, monaco: { glyph: 'M', color: '#f0a5a3' },
}

export function Crest({ id, size = 'md' }: { id: string; size?: 'sm' | 'md' | 'lg' }) {
  const { glyph, color } = crests[id] ?? { glyph: id.slice(0, 1).toUpperCase(), color: '#abc8df' }
  const sizing = { sm: 'size-7 text-xs', md: 'size-11 text-lg', lg: 'size-16 sm:size-20 text-2xl sm:text-3xl' }
  return <span aria-hidden className={`crest inline-grid shrink-0 place-items-center font-black text-slate-950 ${sizing[size]}`} style={{ backgroundColor: color }}>{glyph}</span>
}

export function PanelHeader({ title, description, action }: { title: string; description?: string; action?: ReactNode }) {
  return <header className="flex flex-wrap items-start justify-between gap-3 px-5 pt-5 pb-4">
    <div><h2 className="text-base font-bold text-slate-50">{title}</h2>
      {description && <p className="mt-1 text-sm text-muted">{description}</p>}</div>
    {action}
  </header>
}

export function Empty({ children }: { children: ReactNode }) {
  return <p className="rounded-xl border border-dashed border-line px-5 py-8 text-center text-sm text-muted">{children}</p>
}

export function Pitch({ markers, ball, labels = true, animate = false }: {
  markers: PitchMarker[]; ball?: PitchPoint; labels?: boolean; animate?: boolean
}) {
  const movement = animate ? 'motion-safe:transition-[left,top] duration-200 ease-linear' : ''
  return <div aria-label="二维球场" className="pitch-turf relative isolate aspect-[1.65] min-h-52 overflow-hidden rounded-xl border border-white/15 sm:aspect-[1.95]">
    <div aria-hidden className="pointer-events-none absolute inset-[7%] border border-[#d4efce]/45">
      <div className="absolute inset-y-0 left-1/2 border-l border-[#d4efce]/45" />
      <div className="absolute top-1/2 left-1/2 aspect-square w-[17%] -translate-1/2 rounded-full border border-[#d4efce]/45" />
      <div className="absolute top-1/2 left-1/2 size-1 -translate-1/2 rounded-full bg-[#d4efce]/55" />
      {['left-0', 'right-0'].map(side => <div key={side} className={`absolute top-1/2 h-[52%] w-[17%] -translate-y-1/2 border border-[#d4efce]/45 ${side}`}>
        <div className={`absolute top-1/2 h-1/2 w-[37%] -translate-y-1/2 border border-[#d4efce]/45 ${side}`} />
      </div>)}
      {markers.map(marker => <div className={'absolute z-10 -translate-1/2 ' + movement} key={marker.id}
        style={{ left: marker.point.x + '%', top: marker.point.y + '%' }} title={marker.label}>
        <div className={`grid size-5 place-items-center rounded-full text-[11px] leading-none font-black ring-2 ring-black/25 sm:size-7 sm:text-xs ${marker.side === 'home' ? 'bg-accent text-ink' : 'bg-[#efad99] text-ink'}`}>
          {marker.number || '·'}
        </div>
        {labels && <span className="absolute top-full left-1/2 mt-1 -translate-x-1/2 rounded-sm bg-[#0d281e]/90 px-1 py-0.5 text-[11px] leading-none font-medium whitespace-nowrap text-white sm:text-xs">{marker.label}</span>}
      </div>)}
      {ball && <span className={'absolute z-20 size-2.5 -translate-1/2 rounded-full bg-white shadow-[0_0_0_2px_#0d281e] ' + movement}
        style={{ left: ball.x + '%', top: ball.y + '%' }} />}
    </div>
  </div>
}
