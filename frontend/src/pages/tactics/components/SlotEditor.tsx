import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import { positionLabels } from '@/ui/career/players'
import { formationMarkers } from '@/ui/pitch/formationMarkers'
import { Pitch } from '@/ui/pitch/Pitch'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import { useState } from 'react'

export function SlotEditor({
  draft,
  setDraft,
  roster,
  lineup,
}: {
  draft: Tactic
  setDraft: React.Dispatch<React.SetStateAction<Tactic>>
  roster: Athlete[]
  lineup?: Lineup
}) {
  const [slotId, setSlot] = useState(draft.formation.slots[0]?.id ?? '')
  const currentSlot = draft.formation.slots.find((item) => item.id === slotId)
  function changePoint(axis: 'x' | 'y', value: number) {
    setDraft((previous) => ({
      ...previous,
      formation: {
        slots: previous.formation.slots.map((slot) =>
          slot.id === slotId ? { ...slot, point: { ...slot.point, [axis]: value } } : slot,
        ),
      },
    }))
  }
  return (
    <section className="panel">
      <PanelHeader title="基准站位" description={'当前版本 V' + draft.version} />
      <div className="space-y-4 px-5 pb-5">
        <Pitch
          markers={
            lineup
              ? formationMarkers(draft, lineup, roster)
              : draft.formation.slots.map((slot, index) => ({
                  id: slot.id,
                  label: slot.id,
                  number: index + 1,
                  point: slot.point,
                  side: 'home',
                }))
          }
        />
        {currentSlot ? (
          <div className="grid grid-cols-2 gap-3 md:grid-cols-3">
            <label className="space-y-1 text-sm text-muted">
              <span>阵型槽位</span>
              <select className="field" value={slotId} onChange={(event) => setSlot(event.target.value)}>
                {draft.formation.slots.map((slot) => (
                  <option key={slot.id} value={slot.id}>
                    {slot.id} · {positionLabels[slot.position]}
                  </option>
                ))}
              </select>
            </label>
            {(['x', 'y'] as const).map((axis) => (
              <label className="space-y-1 text-sm text-muted" key={axis}>
                <span>{axis === 'x' ? '纵向站位 X' : '横向站位 Y'}</span>
                <input
                  className="field"
                  type="number"
                  step="any"
                  min={0}
                  max={100}
                  value={Number.isFinite(currentSlot.point[axis]) ? currentSlot.point[axis] : ''}
                  onChange={(event) => changePoint(axis, event.target.valueAsNumber)}
                />
              </label>
            ))}
          </div>
        ) : (
          <Empty>当前阵型没有可配置的槽位。</Empty>
        )}
      </div>
    </section>
  )
}
