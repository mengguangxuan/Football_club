import { useState } from 'react'
import { PreviewMatchPlanApi } from '@/apis/matches/PreviewMatchPlanApi'
import { GetTacticCapabilitiesApi } from '@/apis/tactics/GetTacticCapabilitiesApi'
import { PreviewTacticApi } from '@/apis/tactics/PreviewTacticApi'
import { TranslateCoachTacticApi } from '@/apis/tactics/TranslateCoachTacticApi'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { CoachTactic } from '@/objects/tactics/directives/CoachTactic'
import type { TacticProposal } from '@/objects/tactics/apiTypes/TacticProposal'
import type { TranslationItem, TranslationResult } from '@/objects/tactics/apiTypes/TranslationResult'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { actions, assignmentSummary, entryLines, reviewProblems } from '../functions/review'
import { adoptItems, selectProposals } from '../functions/translation'
import { ProposalReview } from './ProposalReview'

type Props = {
  query: { worldId: string; revision: number; teamId: string }
  proposal: Extract<TacticProposal, { Revise: unknown }>
  lineup?: Lineup
  roster: Athlete[]
  matchId?: string
  disabled: boolean
  changed: boolean
  instruction: string
  setInstruction: (text: string) => void
  add: (entries: CoachTactic[]) => void
  remove: (id: string) => void
}

type Result = { lines: string[] }
type Suggestions = { key: string; items: TranslationItem[]; selected: boolean[] }
type State =
  | { kind: 'pending'; text: string }
  | { kind: 'error'; text: string }
  | { kind: 'done'; result: Result }

export function CoachingDesk(props: Props) {
  const { query, proposal, lineup, roster, matchId, disabled, changed, add, remove } = props
  const { draft, id, baseVersion } = proposal.Revise
  const { instruction, setInstruction } = props
  const [suggestions, setSuggestions] = useState<Suggestions>()
  const [reply, setReply] = useState<{ key: string; state: State }>()
  const deskKey = (text: string, entries: CoachTactic[]) =>
    JSON.stringify([query, id, baseVersion, { ...draft, entries }, lineup, matchId, text])
  const key = deskKey(instruction, draft.entries)
  const review = suggestions?.key === key ? suggestions : undefined
  const state = reply?.key === key ? reply.state : undefined
  const progress = reply?.state.kind === 'pending' ? reply.state.text : undefined
  const pending = progress !== undefined

  async function ask(job: () => Promise<Result | TranslationResult>, text = '正在处理…') {
    setReply({ key, state: { kind: 'pending', text } })
    try {
      const result = await job()
      if ('items' in result) {
        const { at, items } = result
        if (at.worldId !== query.worldId || at.revision !== query.revision) throw new Error('战术提案已过期，请重新生成。')
        if (!items.length) throw new Error('助教未返回提案，请重新生成。')
        setSuggestions({ key, items, selected: selectProposals(items) })
        setReply(undefined)
      } else {
        setReply({ key, state: { kind: 'done', result } })
      }
    } catch (error) {
      setReply({ key, state: { kind: 'error', text: error instanceof Error ? error.message : '暂时无法预览' } })
    }
  }
  function translate() {
    setSuggestions(undefined)
    return new TranslateCoachTacticApi({
      ...query, formation: draft.formation, lineup, matchId, instruction,
    }).send()
  }
  function adopt() {
    if (!review || disabled || pending) return
    const { entries, remaining, instruction: text } = adoptItems(review.items, review.selected)
    if (!entries.length) return
    add(entries)
    setInstruction(text)
    // 只在本次采纳时将余下分项带到新草稿，其他编辑会使旧提案失效。
    setSuggestions(remaining.length ? {
      key: deskKey(text, [...draft.entries, ...entries]),
      items: remaining,
      selected: remaining.map(() => false),
    } : undefined)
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
  async function previewTeam(): Promise<Result> {
    if (!lineup || !matchId) return { lines: ['暂无可用场次或名单。'] }
    const { assignments } = await new PreviewMatchPlanApi({
      ...query, matchId, selection: { tacticId: id, tacticVersion: baseVersion, lineup },
    }).send()
    return { lines: assignments.length ? assignments.map((a) => assignmentSummary(a, draft.entries, roster))
      : ['已保存的方案没有个人战术条目。'] }
  }
  return (
    <section className="panel min-w-0">
      <PanelHeader title="战术助教" description="一次可布置多项战术，勾选要加入草稿的配合。" />
      <div className="grid min-w-0 grid-cols-1 gap-3 px-5 pb-5 text-sm">
        <div className="space-y-3">
          <textarea aria-label="教练指令" maxLength={2000} className="field" rows={3}
            placeholder="阵地战边锋多传中，落后时前锋多打身后。"
            value={instruction} onChange={(e) => setInstruction(e.target.value)} />
          <div className="flex flex-wrap gap-2">
            <button className="primary" disabled={disabled || pending || !instruction.trim()}
              onClick={() => void ask(translate, '助教正在整理战术，遇到疑点会自动复核一次…')}>生成提案</button>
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
          {pending && <p role="status">{progress}</p>}
          {state?.kind === 'error' && <p role="alert">{state.text}</p>}
          {review && (
            <ProposalReview items={review.items} selected={review.selected} roster={roster} disabled={disabled || pending}
              toggle={(index) => setSuggestions({
                ...review, selected: review.selected.map((on, i) => i === index ? !on : on),
              })}
              adopt={adopt} cancel={() => setSuggestions(undefined)} />
          )}
          {draft.entries.length > 0 && <h3 className="font-bold">战术条目 · {draft.entries.length}</h3>}
          {draft.entries.map((entry) => (
            <div key={entry.id} className="space-y-1 rounded-lg bg-inset p-3 wrap-anywhere">
              <button className="float-right ml-2 text-muted" disabled={disabled} onClick={() => remove(entry.id)}>移除</button>
              <strong>{entry.name}</strong>
              <p className="whitespace-pre-wrap text-xs text-muted">「{entry.instruction}」</p>
              {entryLines(entry, roster).map((line, i) => <p key={i}>{line}</p>)}
            </div>
          ))}
        </div>
        <div className="space-y-3">
          <div className="flex flex-wrap gap-2">
            <button className="secondary" disabled={pending || disabled} onClick={() => void ask(check)}>检查草稿</button>
            <button className="secondary" disabled={pending || disabled || changed || !matchId || !lineup}
              onClick={() => void ask(previewTeam)}>本场人员预览</button>
          </div>
          {changed && <p className="text-xs text-muted">保存后可预览本场人选，比赛中请回比赛中心应用。</p>}
          <div aria-live="polite" className="max-h-64 space-y-1 overflow-auto">
            {state?.kind === 'done' && state.result.lines.map((line, i) => <p key={i}>{line}</p>)}
          </div>
        </div>
      </div>
    </section>
  )
}
