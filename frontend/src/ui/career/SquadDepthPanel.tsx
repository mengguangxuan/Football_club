import { useState } from 'react'
import { GetSquadDepthApi } from '@/apis/squad/GetSquadDepthApi'
import { read, useCareer } from '@/layouts/career'
import { tacticAt } from '@/layouts/queries'
import type { SquadDepth } from '@/objects/squad/apiTypes/SquadDepth'
import type { Tactic } from '@/objects/tactics/Tactic'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { positionLabels, shirtName, type SquadPlayer } from './players'
import { scoreNote, Suitability } from './Suitability'

type Props = { roster: SquadPlayer[]; tactic?: Tactic }

export function SquadDepthPanel({ roster, tactic }: Props) {
  const [open, setOpen] = useState(false)
  return (
    <section className="panel mb-4">
      <button type="button" aria-expanded={open} className="flex w-full items-center justify-between gap-3 p-4 text-left"
        onClick={() => setOpen(!open)}>
        <strong>阵容深度</strong>
        <span className="text-sm text-accent">{open ? '收起' : '查看各位置人选与空缺'}</span>
      </button>
      {open && <LoadDepth roster={roster} tactic={tactic} />}
    </section>
  )
}

function LoadDepth({ roster, tactic }: Props) {
  const { at, team: teamId } = useCareer()
  const query = useQuery(JSON.stringify([at, teamId, tactic?.id, tactic?.version]), async () => {
    const current = tactic ?? await tacticAt(at, teamId)
    return new GetSquadDepthApi({ ...read(at), teamId, formation: current.formation }).send()
  })
  return <QueryView query={query}>{depth => <DepthList depth={depth} roster={roster} />}</QueryView>
}

export function DepthList({ depth, roster }: { depth: SquadDepth; roster: SquadPlayer[] }) {
  return (
    <div className="space-y-3 px-4 pb-4 text-sm">
      <p className="font-bold text-accent">可同时覆盖 {depth.covered} / {depth.slots.length} 席 · 空缺 {depth.vacancies.length} 席</p>
      <p className="text-xs text-muted">按当前已保存阵型计算，同一球员最多覆盖一席。{scoreNote}</p>
      <div className="grid items-start gap-2 md:grid-cols-2 xl:grid-cols-3">
        {depth.slots.map(slot => (
          <details key={slot.slotId} className="rounded-xl bg-inset p-3">
            <summary className="cursor-pointer">
              {slot.slotId} · {positionLabels[slot.position]} · {slot.candidates.length} 人
              <span className={'mt-1 block font-bold ' + (slot.assigned ? '' : 'text-amber-300')}>
                {slot.assigned ? shirtName(roster, slot.assigned) : slot.candidates.length ? '空缺 · 人选已覆盖其他位置' : '空缺 · 无本位人选'}
              </span>
            </summary>
            <ul className="mt-2 max-h-64 divide-y divide-line overflow-auto">
              {slot.candidates.map(id => {
                const fit = depth.assessments.find(f => f.athleteId === id && f.position === slot.position)
                return <li key={id} className="py-2">{shirtName(roster, id)}{fit && <Suitability fit={fit} />}</li>
              })}
            </ul>
          </details>
        ))}
      </div>
    </div>
  )
}
