import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Match } from '@/objects/matches/matchplay/Match'
import { SaveTacticApi } from '@/apis/tactics/SaveTacticApi'
import type { Tactic } from '@/objects/tactics/Tactic'
import { live } from '@/ui/career/matches'
import { PanelHeader } from '@/ui/career/PanelHeader'
import type { Run } from '@/layouts/useWorldWrite'
import { useState } from 'react'
import { SlotEditor } from '@/pages/tactics/components/SlotEditor'

import { BehindPair } from './BehindPair'
import { behindEntry, behindId, behindPair } from '../functions/behind'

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
  const [pair, setPair] = useState(() => behindPair(tactic.entries))
  const pairChanged = JSON.stringify(pair) !== JSON.stringify(behindPair(tactic.entries))
  const enabled = Boolean(pair.passer || pair.runner)
  const pairValid = !enabled || (pair.passer !== pair.runner &&
    [pair.passer, pair.runner].every((id) => roster.some((a) => a.id === id)))
  const active = fixture && live(fixture)
  const changed = pairChanged || JSON.stringify(draft) !== JSON.stringify(tactic)
  const coordinatesValid = draft.formation.slots.every(({ point }) =>
    [point.x, point.y].every((value) => Number.isFinite(value) && value >= 0 && value <= 100),
  )
  const valid = coordinatesValid && pairValid
  async function save() {
    if (!valid) return
    const next = { ...draft, version: tactic.version + 1 }
    if (pairChanged) {
      next.entries = (draft.entries ?? []).filter((entry) => entry.id !== behindId)
      if (enabled) next.entries.push(behindEntry(pair.passer, pair.runner))
    }
    await run(async (send) => {
      await send((write) => new SaveTacticApi({ write, teamId, tactic: next }))
    }, '战术方案已保存。')
  }

  return (
    <div className="grid items-start gap-5 xl:grid-cols-[1.4fr_1fr]">
      <SlotEditor draft={draft} setDraft={setDraft} roster={roster} lineup={lineup} />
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
          <BehindPair roster={roster} lineup={lineup} pair={pair} onChange={setPair} />
          {!coordinatesValid && <p role="alert">请将坐标填写在 0 到 100 之间。</p>}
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
