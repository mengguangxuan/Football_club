import { useState } from 'react'
import { PreviewMatchPlanApi } from '@/apis/matches/PreviewMatchPlanApi'
import { GetTacticCapabilitiesApi } from '@/apis/tactics/GetTacticCapabilitiesApi'
import { PreviewBoardSituationApi } from '@/apis/tactics/PreviewBoardSituationApi'
import { PreviewTacticApi } from '@/apis/tactics/PreviewTacticApi'
import { TranslateCoachTacticApi } from '@/apis/tactics/TranslateCoachTacticApi'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { CoachTactic } from '@/objects/tactics/directives/CoachTactic'
import type { TacticProposal } from '@/objects/tactics/apiTypes/TacticProposal'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { playerName } from '@/ui/career/players'
import { actions, assignmentSummary, describe, reviewProblems, situationSummary, targetName } from '../functions/review'
import { behindId } from '../functions/behind'

type Props = {
  query: { worldId: string; revision: number; teamId: string }
  proposal: Extract<TacticProposal, { Revise: unknown }>
  lineup?: Lineup
  roster: Athlete[]
  matchId?: string
  disabled: boolean
  changed: boolean
  add: (entry: CoachTactic) => void
  remove: (id: string) => void
}

type Result = { lines: string[]; candidate?: CoachTactic }
type State =
  | { kind: 'pending' }
  | { kind: 'error'; text: string }
  | { kind: 'done'; result: Result }

export function CoachingDesk(props: Props) {
  const { query, proposal, lineup, roster, matchId, disabled, changed, add, remove } = props
  const { draft, id, baseVersion } = proposal.Revise
  const [instruction, setInstruction] = useState('')
  const [holder, setHolder] = useState('')
  const [reply, setReply] = useState<{ key: string; state: State }>()
  const key = JSON.stringify([query, proposal, lineup, matchId, instruction, holder])
  const state = reply?.key === key ? reply.state : undefined
  const pending = reply?.state.kind === 'pending'
  async function ask(job: () => Promise<Result>) {
    setReply({ key, state: { kind: 'pending' } })
    try {
      const result = await job()
      setReply({ key, state: { kind: 'done', result } })
    } catch (error) {
      setReply({ key, state: { kind: 'error', text: error instanceof Error ? error.message : '暂时无法预览' } })
    }
  }
  const lines = (entry: CoachTactic) => [
    ...entry.rules.map((r) => describe(r, roster)),
    ...entry.runLimits.map((l) => targetName(l.group, roster) + ' · ' + actions[l.kind] + '最多 ' + l.maximum + ' 人'),
  ]
  async function translate(): Promise<Result> {
    const answer = await new TranslateCoachTacticApi({
      ...query, formation: draft.formation, lineup, matchId, instruction,
    }).send()
    const t = answer.translation
    if ('NeedsClarification' in t) return { lines: [t.NeedsClarification.question, '补充上面的原话后重新生成。'] }
    if ('Unsupported' in t) return { lines: ['以下要求暂时无法表达', ...t.Unsupported.requirements] }
    const { name, explanation, rules, runLimits } = t.Proposed
    const candidate = { id: crypto.randomUUID(), name, instruction, rules, runLimits }
    return { lines: [name, explanation, ...lines(candidate)], candidate }
  }
  async function check(): Promise<Result> {
    const { review } = await new PreviewTacticApi({ ...query, proposal }).send()
    if ('Rejected' in review) return { lines: [reviewProblems(review.Rejected.problems, draft.entries)] }
    const { directives, notices } = review.Ready
    return { lines: [
      `校验通过 · ${directives.rules.length} 条有效偏好 · ${directives.runLimits.length} 项人数限制`,
      ...notices.map((n) => 'DuplicateRule' in n ? '等效规则只执行一次。'
        : 'CombinedLimits' in n ? '已合并限额，最多 ' + n.CombinedLimits.effective.maximum + ' 人。'
        : 'PlayerOutsideSquad' in n ? '有指定球员已不在本队。' : '当前阵型缺少指令指定的位置类别。'),
    ] }
  }
  async function rehearse(): Promise<Result> {
    const result = await new PreviewBoardSituationApi({
      ...query, board: { draft, assignments: lineup?.starters ?? [] },
      scene: {
        score: 'Level', possession: { Ours: { phase: 'Transition', holder: { Player: { id: holder } } } },
        ballLane: 'Centre', distances: [],
      },
    }).send()
    const rows = situationSummary(result, roster)
    if (result.gaps.length) rows.push(result.gaps.length + ' 项任务或条件缺少合适人选。')
    return { lines: ['推演假设 · 平局，本队从中路转换进攻。这里只检查条件。', ...rows] }
  }
  async function previewTeam(): Promise<Result> {
    if (!lineup || !matchId) return { lines: ['暂无可用场次或名单。'] }
    const { assignments } = await new PreviewMatchPlanApi({
      ...query, matchId, selection: { tacticId: id, tacticVersion: baseVersion, lineup },
    }).send()
    return { lines: assignments.length ? assignments.map((a) => assignmentSummary(a, draft.entries, roster))
      : ['已保存的方案没有个人战术条目。'] }
  }
  const candidate = state?.kind === 'done' && state.result.candidate
  return (
    <section className="panel xl:col-span-2">
      <PanelHeader title="战术助教" description="提案先加入草稿，确认保存后再到比赛中心应用。" />
      <div className="grid gap-4 px-5 pb-5 text-sm md:grid-cols-2">
        <div className="space-y-3">
          <textarea aria-label="教练指令" maxLength={2000} className="field" rows={3}
            placeholder="例如，B 费多尝试直塞，他持球时库尼亚打身后。"
            value={instruction} onChange={(e) => setInstruction(e.target.value)} />
          <div className="flex flex-wrap gap-2">
            <button className="secondary" disabled={disabled || pending || !instruction.trim()}
              onClick={() => void ask(translate)}>生成提案</button>
            <button className="secondary" disabled={pending} onClick={() => void ask(async () => {
              const caps = await new GetTacticCapabilitiesApi(query).send()
              return { lines: [
                '持球 · ' + caps.withBall.map((a) => actions[a]).join('、'),
                '接应 · ' + caps.support.map((a) => actions['Run' in a ? a.Run.kind : 'StayWide']).join('、'),
                '防守 · ' + caps.defend.map((a) => actions[a]).join('、'),
                ...(!caps.engineVerified ? ['以上为编辑器支持的动作，当前引擎版本尚未核实。'] : []),
              ] }
            })}>可用动作</button>
          </div>
          {draft.entries.filter((e) => e.id !== behindId).map((entry) => (
            <div key={entry.id} className="rounded-lg bg-inset p-3">
              <button className="float-right text-muted" disabled={disabled} onClick={() => remove(entry.id)}>移除</button>
              <strong>{entry.name}</strong>
              {lines(entry).map((line, i) => <p key={i} className="text-muted">{line}</p>)}
            </div>
          ))}
        </div>
        <div className="space-y-3">
          <div className="flex gap-2">
            <select aria-label="假设持球人" className="field min-w-0" value={holder} onChange={(e) => setHolder(e.target.value)}>
              <option value="">选择假设持球人</option>
              {lineup?.starters.map(({ athleteId }) => (
                <option key={athleteId} value={athleteId}>{playerName(roster, athleteId)}</option>
              ))}
            </select>
            <button className="secondary shrink-0" disabled={pending || disabled || !holder || !draft.entries.length}
              onClick={() => void ask(rehearse)}>局面推演</button>
          </div>
          <div className="flex flex-wrap gap-2">
            <button className="secondary" disabled={pending || disabled} onClick={() => void ask(check)}>检查草稿</button>
            <button className="secondary" disabled={pending || disabled || changed || !matchId || !lineup}
              onClick={() => void ask(previewTeam)}>本场人员预览</button>
          </div>
          {changed && <p className="text-muted">保存草稿后可按本场名单预览。</p>}
          <div aria-live="polite" className="max-h-64 space-y-1 overflow-auto">
            {pending && <p>正在处理…</p>}
            {state?.kind === 'error' && <p role="alert">{state.text}</p>}
            {state?.kind === 'done' && state.result.lines.map((line, i) => <p key={i}>{line}</p>)}
          </div>
          {candidate && <button className="primary" disabled={disabled} onClick={() => {
            add(candidate)
            setReply(undefined)
            setInstruction('')
          }}>加入草稿</button>}
        </div>
      </div>
    </section>
  )
}
