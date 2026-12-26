import type { PracticeFrame } from '@/objects/matches/apiTypes/PracticeFrame'
import type { Position } from '@/objects/athlete/athlete/Position'
import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import type { Board } from '@/objects/tactics/apiTypes/Board'
import { shirtName, positionLabels, type SquadPlayer } from '@/ui/career/players'
import { playerIds, type StageEdit } from '../functions/staging'
import { useStageDrag } from '../hooks/useStageDrag'

const roles: Record<Position, string> = {
  Goalkeeper: 'GK', CentreBack: 'CB', FullBack: 'FB', DefensiveMidfield: 'DM', CentralMidfield: 'CM',
  AttackingMidfield: 'AM', Winger: 'W', Striker: 'ST',
}
const lime = '#d1f98c'
const sky = '#7ce7ff'
const ink = '#0b2225'
const xy = (p: FormationPoint) => [40 + 6.4 * p.y, 581 - 5.46 * p.x]

function Field() {
  return <>
    <defs>
      <radialGradient id="practice-grass">
        <stop stopColor="#246453" /><stop offset="1" stopColor="#103c34" />
      </radialGradient>
      <pattern id="practice-stripes" width="720" height="91" patternUnits="userSpaceOnUse">
        <rect width="720" height="45.5" fill="#fff" opacity=".035" />
      </pattern>
    </defs>
    <rect width="720" height="630" fill="url(#practice-grass)" />
    <rect width="720" height="630" fill="url(#practice-stripes)" />
    <g fill="none" stroke="white" strokeWidth="1.6" opacity=".42">
      <rect x="40" y="35" width="640" height="546" />
      <path d="M40 308H680" />
      <circle cx="360" cy="308" r="57" /><circle cx="360" cy="308" r="2" fill="white" />
      {[false, true].map((bottom) => (
        <g key={String(bottom)} transform={bottom ? 'translate(0 616) scale(1 -1)' : undefined}>
          <path d="M175 35V121H545V35 M273 35V65H447V35 M320 35V20H400V35 M305 121Q360 168 415 121" />
          <circle cx="360" cy="93" r="2" fill="white" />
        </g>
      ))}
    </g>
    <text x="42" y="24" fontSize="14" fill="white" opacity=".72" letterSpacing="2">进攻方向 ↑</text>
  </>
}

export function RehearsalPitch({ board, roster, frames, frame, highlight, locked, edit }: {
  board: Board; roster: SquadPlayer[]; frames: PracticeFrame[]; frame: PracticeFrame
  highlight: number | null; locked: boolean; edit: (action: StageEdit) => void
}) {
  const { live, bind } = useStageDrag(edit, !locked, (x, y) => {
    const distance = (p: FormationPoint) => {
      const [cx, cy] = xy(p)
      return Math.hypot(cx - x, cy - y)
    }
    const { side, index, point } = markers.reduce((a, b) => distance(a.point) <= distance(b.point) ? a : b)
    return { marker: { side, index }, point }
  })
  const ids = playerIds(board)
  // Draw the numbered team last so a challenge doesn't hide the shirt number.
  const markers = ([1, 0] as const).flatMap((side) =>
    (side ? frame.opponents : frame.players).map((p, index) => {
      const picked = live?.marker.side === side && live.marker.index === index
      const point = picked ? live.point : p
      const holder = frame.owner === side && frame.holder === index
      const role = board.draft.formation.slots[index].position
      const name = side ? '陪练 ' + (index + 1) : shirtName(roster, ids[index])
      const number = side ? undefined : roster.find((p) => p.id === ids[index])?.shirt?.number
      return { side, index, role, name, number, holder, picked, point }
    }))
  const carrier = markers.find((m) => m.holder)
  const [bx, by] = xy(carrier?.picked ? carrier.point : frame.ball)
  const trail = frames.filter((f) => f.ms >= frame.ms - 1600 && f.ms < frame.ms)
  return <svg viewBox="0 0 720 630" className="block max-h-[62vh] w-full rounded-xl border border-white/10 bg-[#103c34]"
    role="group" aria-label="战术演练场，向上进攻。暂停后可拖动双方球员，点选持球人">
    <Field />
    {!live && trail.length > 0 && <g pointerEvents="none" fill="none" strokeLinecap="round">
      {markers.map(({ side, index }) => {
        const line = [...trail,frame].map((f) => xy((side ? f.opponents : f.players)[index]).join(','))
        return <polyline key={side + '-' + index} stroke={side ? '#ff9b8d' : lime}
          strokeWidth={side === 0 && highlight === index ? 4 : 2.5} opacity={side ? .32 : .68} points={line.join(' ')} />
      })}
      <polyline stroke={sky} strokeWidth="3" strokeDasharray="4 6" points={[...trail,frame].map((f) => xy(f.ball).join(',')).join(' ')} />
    </g>}
    {markers.map(({ side, index, point, role, name, number, holder, picked }) => {
      const [x,y] = xy(point)
      const active = picked || holder || (!side && index === highlight)
      const color = side ? '#ff9b8d' : lime
      return <g key={side + '-' + index} {...bind({ side, index }, point)} transform={'translate(' + x + ',' + y + ')'}
        textAnchor="middle" aria-label={name + ' · ' + positionLabels[role] + (holder ? ' · 持球' : '')}>
        <title>{name} · {positionLabels[role]}</title>
        <circle r="22" fill="transparent" />
        {active && <circle r="15" fill={color} fillOpacity=".12" stroke={holder ? sky : color} strokeWidth="1.8" />}
        <circle r={active ? 11.5 : side ? 9.5 : 11} fill={color} stroke={ink} strokeWidth="1.5" />
        {!holder && <text y={number ? 3.8 : 3} fill={ink} fontSize={number ? 11 : side ? 8 : 9}
          fontWeight="800">{number ?? roles[role]}</text>}
      </g>
    })}
    {markers.map(({ side, index, point, name, holder, picked }) => {
      if (!picked && !holder && (side || index !== highlight)) return null
      const [x, y] = xy(point)
      const label = name.length > 17 ? name.slice(0, 16) + '…' : name
      const width = Math.min(175, Math.max(68, label.length * 9 + 18))
      const cx = Math.max(width / 2 + 4, Math.min(716 - width / 2, x))
      const cy = y + (point.x < 6 || (!holder && point.x < 93) ? -30 : 30)
      return <g key={side + '-' + index} pointerEvents="none" transform={'translate(' + cx + ',' + cy + ')'}>
        <rect x={-width / 2} y="-12" width={width} height="24" rx="6" fill={ink} />
        <text y="5" textAnchor="middle" fill={side ? '#ff9b8d' : lime} fontWeight="700" fontSize="15">{label}</text>
      </g>
    })}
    {(carrier || frame.ms > 0) && <g pointerEvents="none" transform={'translate(' + bx + ',' + by + ')'}>
      <ellipse rx="7" ry="3.5" fill="black" opacity=".4" />
      <g transform={'translate(0,' + -Math.min(34, frame.height * 6) + ') scale(.78)'}>
        <circle r="9" fill="white" stroke={ink} strokeWidth="2" />
        <path d="M0 -5L5 -1L3 5H-3L-5 -1Z" fill={ink} />
      </g>
    </g>}
  </svg>
}
