import { useState } from 'react'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { Tactic } from '@/objects/tactics/Tactic'
import { SaveTacticApi } from '@/apis/tactics/SaveTacticApi'
import { PreviewTacticApi } from '@/apis/tactics/PreviewTacticApi'
import { useCareer, read } from '@/layouts/career'
import { live } from '@/ui/career/matches'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { SlotEditor } from './SlotEditor'
import { CoachingDesk } from './CoachingDesk'
import { TacticHistory } from './TacticHistory'
import { Situation, type TacticView } from './Situation'
import { reviewProblems } from '../functions/review'

interface Props {
  tactic: Tactic
  instruction: string
  setInstruction: (text: string) => void
  lineup: Lineup
  change: (lineup: Lineup) => void
  roster: Athlete[]
  fixture?: Match
}

export function Editor({ tactic, instruction, setInstruction, lineup, change, roster, fixture }: Props) {
  const { at, team: teamId, busy, run } = useCareer()
  const [draft, setDraft] = useState(tactic)
  const [showHistory, setShowHistory] = useState(false)
  const [view, setView] = useState<TacticView>('edit')
  const tab = view === 'manual' ? 'rehearse' : view
  const active = fixture && live(fixture)
  const changed = JSON.stringify(draft) !== JSON.stringify(tactic)
  const { formation, instructions, entries } = draft
  const valid = formation.slots.every(({ point }) =>
    [point.x, point.y].every((value) => Number.isFinite(value) && value >= 0 && value <= 100),
  )
  const query = { ...read(at), teamId }
  const proposal = { Revise: { id: tactic.id, baseVersion: tactic.version, draft: { formation, instructions, entries } } }
  async function save() {
    if (!valid || !changed) return
    await run(async (send) => {
      const { review } = await new PreviewTacticApi({ ...query, proposal }).send()
      if ('Rejected' in review) throw new Error(reviewProblems(review.Rejected.problems, entries))
      await send((write) => new SaveTacticApi({ write, teamId, proposal }))
      change(lineup)
    }, '战术方案已保存。')
  }

  return (
    <>
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <div className="inline-flex rounded-xl border border-line bg-inset p-1">
          {([['布置战术', 'edit'], ['局面推演', 'scene'], ['战术演练', 'rehearse']] as const).map(([label, target]) => (
            <button key={label} type="button" aria-pressed={tab === target}
              onClick={() => { if (tab !== target) setView(target) }}
              className="rounded-lg px-2 py-2 text-sm font-bold text-muted hover:text-white aria-pressed:bg-accent aria-pressed:text-ink sm:px-4">
              {label}
            </button>
          ))}
        </div>
        <span className="text-xs text-muted">{tab === 'rehearse'
          ? (changed ? '未保存草稿' : 'V' + tactic.version) + ' · GRF 试跑，不计入比赛'
          : tab === 'scene' ? '随条件自动更新 · 仅检查草稿，不推进比赛' : '加入草稿后即可推演，无需先保存'}</span>
        <button type="button" className="secondary ml-auto" aria-expanded={showHistory}
          onClick={() => setShowHistory(open => !open)}>
          {showHistory ? '收起历史' : '版本历史'}
        </button>
      </div>
      {showHistory && <TacticHistory key={JSON.stringify([query, tactic.id, tactic.version])}
        tactic={tactic} roster={roster} />}
      <Situation view={view} setView={setView} query={query} board={{ draft: proposal.Revise.draft, assignments: lineup.starters }}
        roster={roster} valid={valid} />
      <div className={tab !== 'edit' ? 'hidden' : 'grid items-start gap-5 xl:grid-cols-[minmax(0,1.45fr)_minmax(0,1fr)]'}>
        <SlotEditor formation={formation} saved={tactic.formation} roster={roster} lineup={lineup}
          disabled={busy} change={(next) => setDraft((d) => ({ ...d, formation: next }))} />
        <div className="grid min-w-0 gap-5">
          <CoachingDesk
            instruction={instruction} setInstruction={setInstruction}
            query={query} proposal={proposal} lineup={lineup} roster={roster} matchId={fixture?.id}
            disabled={busy || !valid} changed={changed}
            add={(entries) => setDraft((d) => ({ ...d, entries: [...d.entries, ...entries] }))}
            remove={(id) => setDraft((d) => ({ ...d, entries: d.entries.filter((e) => e.id !== id) }))}
          />
          <section className="panel">
            <PanelHeader title="球队设置" action={
              <span className="text-sm text-muted">V{tactic.version}{changed && <span className="text-accent"> · 未保存</span>}</span>
            } />
            <div className="space-y-4 px-5 pb-5">
              {(['defenseWidth', 'offenseDepth'] as const).map((key) => (
                <label key={key} className="block text-sm">
                  {key === 'defenseWidth' ? '防守宽度' : '进攻纵深'} · {Math.round(instructions[key] * 100)}%
                  <input className="mt-2 block w-full accent-accent" type="range" min={0} max={1} step={0.01}
                    value={instructions[key]} disabled={busy}
                    onChange={(event) => setDraft({
                      ...draft, instructions: { ...instructions, [key]: event.target.valueAsNumber },
                    })} />
                </label>
              ))}
              {!valid && <p role="alert">请将坐标填写在 0 到 100 之间。</p>}
              <button className="primary w-full" disabled={busy || !valid || !changed} onClick={() => void save()}>
                {active ? '保存新版本，回比赛中心应用' : '保存战术'}
              </button>
            </div>
          </section>
        </div>
      </div>
    </>
  )
}
