import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Position } from '@/objects/athlete/athlete/Position'
import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import type { Board } from '@/objects/tactics/apiTypes/Board'
import type { Scene } from '@/objects/tactics/apiTypes/Scene'
import type { TacticRehearsal } from '@/objects/tactics/apiTypes/TacticRehearsal'
import { playerName, positionLabels } from '@/ui/career/players'
import { actionOf, holderOf, isPass, pointAt } from '../functions/rehearsal'
import { frameFormation, type StageEdit } from '../functions/staging'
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
      {[lime, sky].map((color) => (
        <marker key={color} id={'tip-' + color.slice(1)} viewBox="0 0 12 12" markerWidth="4" markerHeight="4"
          refX="9" refY="6" orient="auto"><path fill={color} d="M0 0L12 6L0 12L3 6Z" /></marker>
      ))}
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

export function RehearsalPitch({ board, scene, roster, result, time, highlight, playing, edit }: {
  board: Board; scene: Scene; roster: Athlete[]; result: TacticRehearsal; time: number; highlight: string | null
  playing: boolean; edit: (action: StageEdit) => void
}) {
  const { live, bind } = useStageDrag(edit, !playing, 'Ours' in scene.possession)
  const holder = holderOf(scene)
  const slotPlayers = new Map(board.assignments.map((a) => [a.slotId, a.athleteId]))
  const onBall = result.paths.find((r) => 'WithBall' in r.instruction)
  const players = frameFormation(board, scene, result, time).slots.flatMap((slot) => {
    const id = slotPlayers.get(slot.id)
    if (!id) return []
    const path = result.paths.find((p) => p.player === id)
    const pos = live?.slotId === slot.id ? live.point : slot.point
    const labelAbove = pos.x < 1 || (path && actionOf(path.instruction) === 'DropDeep' && pos.x < 97)
    return [{ id, slotId: slot.id, pos, role: slot.position, involved: !!path || id === holder, labelAbove }]
  })
  const released = !live && onBall && isPass(onBall) && time > onBall.startMs
  const ball = live ? (holder ? players.find((p) => p.id === holder)?.pos : !live.slotId ? live.point : result.ball)
    : onBall ? pointAt(onBall, time) : result.ball
  const [bx, by] = ball ? xy(ball) : [0, 0]
  return (
    <svg viewBox="0 0 720 630" className="block max-h-[63vh] w-full rounded-xl border border-white/10 bg-[#103c34]"
      role="group" aria-label="战术演练场，向上进攻，暂停后可拖动球员或使用方向键摆位">
      <Field />
      {!live && result.paths.map((p) => {
        const color = isPass(p) ? sky : lime
        const path = 'M' + xy(p.start) + ' Q' + xy(p.via) + ' ' + xy(p.end)
        return <g key={p.player} opacity={highlight && highlight !== p.player ? .22 : 1}>
          <path d={path} stroke={ink} strokeWidth="7" fill="none" opacity=".32" />
          <path d={path} stroke={color} strokeWidth="4" fill="none" strokeLinecap="round"
            strokeDasharray={isPass(p) ? '9 10' : undefined} markerEnd={'url(#tip-' + color.slice(1) + ')'} />
          {time > p.startMs && <circle cx={xy(p.start)[0]} cy={xy(p.start)[1]} r="7" stroke={color} strokeWidth="2" fill={ink} />}
        </g>
      })}
      {/* Keep the grabbed node in DOM order throughout a drag to preserve pointer capture. */}
      {players.sort((a, b) => Number(a.involved) - Number(b.involved)).map(({ id, slotId, role, pos, involved, labelAbove }) => {
        const active = involved || live?.slotId === slotId
        const [x, y] = xy(pos)
        const name = playerName(roster, id)
        const label = name.length > 15 ? name.slice(0, 14) + '…' : name
        const color = id === holder ? sky : active ? lime : '#e9f1f0'
        const width = Math.min(154, Math.max(66, label.length * 9 + 14))
        return <g key={id} transform={'translate(' + x + ',' + y + ')'} textAnchor="middle"
          {...bind({ slotId, player: id }, pos)} aria-label={name + ' · ' + positionLabels[role] + (id === holder ? ' · 持球' : '')}
          opacity={!live && highlight && highlight !== id ? .45 : active ? 1 : .78}>
          <title>{name} · {positionLabels[role]}</title>
          <circle r="25" fill="transparent" />
          {active && <circle r="25" stroke={color} strokeWidth={highlight === id ? 4 : 2} fill={color} fillOpacity=".16" />}
          <circle r={active ? 20 : 16} fill={color} stroke={ink} strokeWidth="2" />
          <text y="5" fill={ink} fontSize={active ? 16 : 14} fontWeight="800">{roles[role]}</text>
          {active && <g pointerEvents="none" transform={'translate(' + (Math.max(width / 2 + 4, Math.min(716 - width / 2, x)) - x) + (labelAbove ? ' -38)' : ' 38)')}>
            <rect x={-width / 2} y="-12" width={width} height="24" rx="6" fill={ink} />
            <text y="5" fill={color} fontWeight="700" fontSize="15">{label}</text>
          </g>}
        </g>
      })}
      {ball && <g {...(holder ? { pointerEvents: 'none' } : { ...bind(null,ball), 'aria-label': '对方持球人' })}
        transform={'translate(' + (bx + (holder && !released ? 18 : 0)) + ',' + (by - (holder && !released ? 17 : 0)) + ')'}>
        {'Theirs' in scene.possession && <circle r="19" fill="#eb7969" stroke={ink} strokeWidth="2" />}
        <circle r="10" fill="white" stroke={ink} strokeWidth="2" />
        <path d="M0 -5L5 -1L3 5H-3L-5 -1Z" fill={ink} />
      </g>}
    </svg>
  )
}
