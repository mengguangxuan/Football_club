import { useState } from 'react'
import { SaveTacticApi } from '../../../apis/matches/SaveTacticApi'
import type { Fixture, Lineup, Tactic } from '../../../apis/matches/objects/match'
import type { Athlete } from '../../../apis/squad/objects/squad'
import { formationMarkers, live, positionLabels } from '../functions/football'
import type { Run } from '../objects/desk'
import { Empty, PanelHeader, Pitch } from './Visuals'

type Option<T extends string> = readonly [T, string]

export function Tactics({ tactic, lineup, roster, fixture, busy, run, isNew }: {
  tactic: Tactic; lineup?: Lineup; roster: Athlete[]; fixture?: Fixture; busy: boolean; run: Run; isNew: boolean
}) {
  const [draft, setDraft] = useState(tactic)
  const [slotId, setSlot] = useState(tactic.formation.slots[0]?.id ?? '')
  const currentSlot = draft.formation.slots.find(item => item.id === slotId)
  const active = fixture && live(fixture)
  const changed = JSON.stringify(draft) !== JSON.stringify(tactic)
  const valid = draft.formation.slots.every(({ point }) =>
    [point.x, point.y].every(value => Number.isFinite(value) && value >= 0 && value <= 100))

  function changePoint(axis: 'x' | 'y', value: number) {
    setDraft(previous => ({ ...previous, formation: {
      slots: previous.formation.slots.map(slot => slot.id === slotId
        ? { ...slot, point: { ...slot.point, [axis]: value } } : slot),
    } }))
  }
  async function save() {
    if (!valid) return
    const next = { ...draft, version: isNew ? 1 : tactic.version + 1 }
    await run(async send => {
      await send(write => new SaveTacticApi({ write, tactic: next }))
    }, '战术方案已保存。')
  }

  return <div className="grid items-start gap-5 xl:grid-cols-[1.4fr_1fr]">
    <section className="panel">
      <PanelHeader title="基准站位" description={isNew ? '新战术' : '当前版本 V' + tactic.version} />
      <div className="space-y-4 px-5 pb-5">
        <Pitch markers={lineup ? formationMarkers(draft, lineup, roster) : draft.formation.slots.map((slot, index) => ({
          id: slot.id, label: slot.id, number: index + 1, point: slot.point, side: 'home',
        }))} />
        {currentSlot ? <div className="grid grid-cols-2 gap-3 md:grid-cols-3">
          <Select label="阵型槽位" value={slotId} options={draft.formation.slots.map(slot => [slot.id, slot.id + ' · ' + positionLabels[slot.position]])}
            onChange={setSlot} />
          {(['x', 'y'] as const).map(axis => <label className="space-y-1 text-sm text-muted" key={axis}>
            <span>{axis === 'x' ? '纵向站位 X' : '横向站位 Y'}</span>
            <input className="field" type="number" step="any" min={0} max={100} value={Number.isFinite(currentSlot.point[axis]) ? currentSlot.point[axis] : ''}
              onChange={event => changePoint(axis, event.target.valueAsNumber)} />
          </label>)}
        </div> : <Empty>当前阵型没有可配置的槽位。</Empty>}
      </div>
    </section>
    <section className="panel">
      <PanelHeader title="阵型方案" />
      <div className="space-y-5 px-5 pb-5">
        <p className="text-sm text-muted">选择槽位，修改纵向和横向坐标。比赛中球员会根据球的位置和攻守局势调整站位。</p>
        {!valid && <p role="alert">请将坐标填写在 0 到 100 之间。</p>}
        <button className="primary w-full" disabled={busy || !valid || (!changed && !isNew)} onClick={() => void save()}>
          {active ? '保存供下场使用' : '保存战术'}
        </button>
      </div>
    </section>
  </div>
}

function Select<T extends string>({ label, value, options, onChange }: {
  label: string; value: T; options: readonly Option<T>[]; onChange: (value: T) => void
}) {
  return <label className="space-y-1 text-sm text-muted"><span>{label}</span>
    <select className="field" value={value} onChange={event => onChange(event.target.value as T)}>
      {options.map(([key, title]) => <option key={key} value={key}>{title}</option>)}
    </select>
  </label>
}
