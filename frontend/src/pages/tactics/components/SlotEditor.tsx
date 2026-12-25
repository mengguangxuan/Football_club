import { useState } from 'react'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Position } from '@/objects/athlete/athlete/Position'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Formation } from '@/objects/tactics/Formation'
import type { FormationPoint } from '@/objects/tactics/FormationPoint'
import { playerName, positionLabels } from '@/ui/career/players'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { arrange, updateSlot, type Shape } from '../functions/formation'
import { FormationBoard } from './FormationBoard'

interface Props {
  formation: Formation
  saved: Formation
  roster: Athlete[]
  lineup: Lineup
  disabled: boolean
  change: (formation: Formation) => void
}

export function SlotEditor({ formation, saved, roster, lineup, disabled, change }: Props) {
  const { slots } = formation
  const [selected, select] = useState(() => slots.find((s) => s.position === 'CentralMidfield')?.id ?? slots[0].id)
  const current = slots.find((slot) => slot.id === selected)!
  const [full, setFull] = useState(false)
  const needsFull = slots.some((s) => s.point.x > 50)
  const depth = full || needsFull ? 100 : 50
  const names = new Map(lineup.starters.map((s) => [s.slotId, playerName(roster, s.athleteId)]))
  const keeper = current.position === 'Goalkeeper'
  const midfielder = slots.filter((s) => s.position === 'CentralMidfield').length
  const move = (id: string, point: FormationPoint) => change(updateSlot(formation, id, { point }))
  function preset(shape: Shape) {
    setFull(false)
    const next = arrange(formation, shape)
    select(next.slots.find((s) => s.position === (shape === '4-2-3-1' ? 'AttackingMidfield' : 'CentralMidfield'))!.id)
    change(next)
  }
  return (
    <section className="panel min-w-0">
      <PanelHeader title="战术板" action={
        <div className="flex gap-2">
          {(['4-3-3', '4-2-3-1'] as const).map((shape) => (
            <button key={shape} type="button" className="secondary tabular-nums" disabled={disabled}
              onClick={() => preset(shape)}>{shape}</button>
          ))}
          <button className="px-1 text-xs text-muted hover:text-white" type="button"
            disabled={disabled || JSON.stringify(saved) === JSON.stringify(formation)}
            onClick={() => change(saved)}>还原阵型</button>
        </div>
      } />
      <div className="space-y-3 px-3 pb-5 sm:px-5">
        <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted">
          <span>↑ 进攻方向　拖动调整站位，点选更改职责</span>
          <button className="font-semibold text-accent disabled:text-muted" type="button" disabled={needsFull}
            title={needsFull ? '所有球员回到本方半场后可切换半场视图' : undefined}
            onClick={() => setFull(!full)}>{depth === 50 ? '查看全场' : needsFull ? '全场' : '查看半场'}</button>
        </div>
        <FormationBoard slots={slots} names={names} selected={selected} depth={depth} disabled={disabled}
          select={select} move={move} />
        <fieldset disabled={disabled} className="grid grid-cols-2 gap-2 text-xs text-muted sm:grid-cols-[1.7fr_1.2fr_0.85fr_0.85fr]">
          <label className="min-w-0 space-y-1">
            <span>选中球员</span>
            <select className="field" value={selected} onChange={(e) => select(e.target.value)}>
              {slots.map((slot, index) => (
                <option key={slot.id} value={slot.id}>
                  {names.get(slot.id) ?? '空位 ' + (index + 1)} · {positionLabels[slot.position]}
                </option>
              ))}
            </select>
          </label>
          <label className="min-w-0 space-y-1">
            <span>位置职责</span>
            <select className="field" value={current.position} disabled={keeper}
              onChange={(e) => change(updateSlot(formation, selected, { position: e.target.value as Position }))}>
              {Object.entries(positionLabels).filter(([key]) => keeper === (key === 'Goalkeeper')).map(([key, label]) =>
                <option key={key} value={key}>{label}</option>)}
            </select>
          </label>
          {(['x', 'y'] as const).map((axis) => (
            <label key={axis} className="min-w-0 space-y-1">
              <span>{axis === 'x' ? '纵向 X' : '横向 Y'}</span>
              <input className="field" type="number" min={0} max={100} step="any"
                value={Number.isFinite(current.point[axis]) ? current.point[axis] : ''}
                onChange={(e) => move(selected, { ...current.point, [axis]: e.target.valueAsNumber })} />
            </label>
          ))}
        </fieldset>
        <p className="text-xs text-muted" aria-live="polite">
          后腰 {slots.filter((s) => s.position === 'DefensiveMidfield').length} · 中前卫 {midfielder} · 前腰 {slots.filter((s) => s.position === 'AttackingMidfield').length}
          <span className="ml-3">拖动保留职责，方向键可微调。</span>
        </p>
      </div>
    </section>
  )
}
