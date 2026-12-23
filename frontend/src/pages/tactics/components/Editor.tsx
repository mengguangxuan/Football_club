import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Match } from '@/objects/matches/matchplay/Match'
import { SaveTacticApi } from '@/apis/matches/SaveTacticApi'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import { positionLabels } from '@/ui/career/players'
import { live } from '@/ui/career/matches'
import { formationMarkers } from '@/ui/pitch/formationMarkers'
import { Pitch } from '@/ui/pitch/Pitch'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import type { Run } from '@/layouts/useWorldWrite'
import { useState } from 'react'
type Option<T extends string> = readonly [T, string]

export function Editor({
  teamId,
  tactic,
  lineup,
  roster,
  fixture,
  busy,
  run,
}: {
  tactic: Tactic
  lineup?: Lineup
  roster: Athlete[]
  fixture?: Match
  busy: boolean
  run: Run
  teamId: string
}) {
  const [draft, setDraft] = useState(tactic)
  const [slotId, setSlot] = useState(tactic.formation.slots[0]?.id ?? '')
  const currentSlot = draft.formation.slots.find((item) => item.id === slotId)
  const active = fixture && live(fixture)
  const changed = JSON.stringify(draft) !== JSON.stringify(tactic)
  const valid = draft.formation.slots.every(({ point }) =>
    [point.x, point.y].every((value) => Number.isFinite(value) && value >= 0 && value <= 100),
  )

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
  async function save() {
    if (!valid) return
    const next = { ...draft, version: tactic.version + 1 }
    await run(async (send) => {
      await send((write) => new SaveTacticApi({ write, teamId, tactic: next }))
    }, '战术方案已保存。')
  }

  return (
    <div className="grid items-start gap-5 xl:grid-cols-[1.4fr_1fr]">
      <section className="panel">
        <PanelHeader title="基准站位" description={'当前版本 V' + tactic.version} />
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
              <Select
                label="阵型槽位"
                value={slotId}
                options={draft.formation.slots.map((slot) => [
                  slot.id,
                  slot.id + ' · ' + positionLabels[slot.position],
                ])}
                onChange={setSlot}
              />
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
      <section className="panel">
        <PanelHeader title="阵型方案" />
        <div className="space-y-5 px-5 pb-5">
          <p className="text-sm text-muted">
            选择槽位，修改纵向和横向坐标。比赛中球员会根据球的位置和攻守局势调整站位。
          </p>
          {(['defenseWidth', 'offenseDepth'] as const).map((key) => (
            <label key={key} className="block text-sm">
              {key === 'defenseWidth' ? '防守宽度' : '进攻纵深'} · {Math.round(draft.instructions[key] * 100)}
              %
              <input
                className="mt-2 block w-full"
                type="range"
                min={0}
                max={1}
                step={0.01}
                value={draft.instructions[key]}
                onChange={(event) =>
                  setDraft({
                    ...draft,
                    instructions: { ...draft.instructions, [key]: event.target.valueAsNumber },
                  })
                }
              />
            </label>
          ))}
          {!valid && <p role="alert">请将坐标填写在 0 到 100 之间。</p>}
          <button
            className="primary w-full"
            disabled={busy || !valid || !changed}
            onClick={() => void save()}
          >
            {active ? '保存新版本，回比赛中心应用' : '保存战术'}
          </button>
        </div>
      </section>
    </div>
  )
}

function Select<T extends string>({
  label,
  value,
  options,
  onChange,
}: {
  label: string
  value: T
  options: readonly Option<T>[]
  onChange: (value: T) => void
}) {
  return (
    <label className="space-y-1 text-sm text-muted">
      <span>{label}</span>
      <select className="field" value={value} onChange={(event) => onChange(event.target.value as T)}>
        {options.map(([key, title]) => (
          <option key={key} value={key}>
            {title}
          </option>
        ))}
      </select>
    </label>
  )
}
