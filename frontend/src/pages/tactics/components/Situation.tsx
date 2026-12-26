import { useState } from 'react'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Board } from '@/objects/tactics/apiTypes/Board'
import type { SituationPreview } from '@/objects/tactics/apiTypes/SituationPreview'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { playerName, positionLabels } from '@/ui/career/players'
import { FormationBoard } from './FormationBoard'
import { SceneControls, DistanceControls } from './SceneControls'
import { fromScene, initialConditions, toScene, type Conditions } from '../functions/scene'
import { Rehearsal } from './Rehearsal'
import { ballLane, type Placement } from '../functions/staging'
import { actions, playerAdvice, situationSummary, targetName } from '../functions/review'
import { useSituation } from '../hooks/useSituation'

function Findings({ result, roster, board }: { result: SituationPreview; roster: Athlete[]; board: Board }) {
  const labels = situationSummary(result, roster)
  const { evaluations, gaps, constraints } = result
  const count = (kind: 'Matched' | 'Unknown' | 'Missed') => evaluations.filter((e) => e.status === kind).length
  const order = { Matched: 0, Unknown: 1, Missed: 2 }
  const entries = new Map(board.draft.entries.map((e) => [e.id, e.name]))
  return (
    <>
      <div className="flex flex-wrap gap-x-4 gap-y-1 text-sm font-semibold tabular-nums">
        <span className="text-accent">满足 {count('Matched')}</span>
        <span className="text-amber-200">信息不足 {count('Unknown')}</span>
        <span className="text-muted">未满足 {count('Missed')}</span>
      </div>
      {constraints.map(({ limit }, index) => (
        <p key={index} className="text-xs text-sky-200">
          {targetName(limit.group, roster)} · {actions[limit.kind]}同时最多 {limit.maximum} 人
        </p>
      ))}
      {gaps.map((gap, index) => {
        const [ref, what] = 'Executor' in gap ? [gap.Executor.rule, '执行人'] as const
          : 'Carrier' in gap ? [gap.Carrier.rule, '持球队友'] as const : [gap.RunGroup.limit, '限额组成员'] as const
        return <p key={index} className="text-xs text-amber-200">{entries.get(ref.entryId)} · 缺少合适的{what}</p>
      })}
      <ul className="max-h-64 divide-y divide-line overflow-y-auto text-sm">
        {evaluations.map((r, i) => ({ ...r, text: labels[i] })).sort((a, b) => order[a.status] - order[b.status])
          .map(({ rule, player, text, status }) => (
            <li key={JSON.stringify([rule, player])} className="flex items-start gap-2 py-2">
              <span aria-hidden className={'mt-1.5 size-2 shrink-0 rounded-full ' +
                (status === 'Matched' ? 'bg-accent' : status === 'Unknown' ? 'bg-amber-200' : 'bg-slate-500')} />
              <span>{text}<span className="block text-xs text-muted">{entries.get(rule.entryId)} · 第 {rule.index + 1} 条</span></span>
            </li>
          ))}
      </ul>
    </>
  )
}

export type TacticView = 'edit' | 'scene' | 'rehearse' | 'manual'

export function Situation({ view, setView, query, board: opening, roster, valid }: {
  view: TacticView
  setView: (view: TacticView) => void
  query: { worldId: string; revision: number; teamId: string }
  board: Board
  roster: Athlete[]
  valid: boolean
}) {
  const [conditions, setConditions] = useState(initialConditions)
  const [distancePlayer, selectDistancePlayer] = useState('')
  const [placement, setPlacement] = useState<Omit<Placement, 'scene'> & { key: string }>()
  const key = JSON.stringify([opening.draft.formation, opening.assignments])
  const placed = placement?.key === key ? placement : undefined
  const board = placed ? { ...opening, draft: { ...opening.draft, formation: placed.formation } } : opening
  const opponentBall = placed?.opponentBall && conditions.side === 'Theirs' && conditions.confirmed &&
    (!conditions.lane || ballLane(placed.opponentBall) === conditions.lane) ? placed.opponentBall : null
  const { assignments, draft } = board
  const scene = toScene(conditions, assignments)
  const empty = !draft.entries.length
  const { reply, retry } = useSituation(view === 'scene' && scene && valid && !empty ? { ...query, board, scene } : null)
  if (view === 'edit') return null
  if (view !== 'scene') return (
    <Rehearsal query={query} board={board} roster={roster} valid={valid} manual={view === 'manual'}
      opening={opening.draft.formation} custom={!!placed} opponentBall={opponentBall}
      scene={scene} setView={setView} place={({ scene, formation, opponentBall }, next) => {
        setPlacement({ key, formation, opponentBall })
        setConditions(fromScene(scene))
        setView(next)
      }} />
  )
  const { slots } = draft.formation
  const assigned = new Map(assignments.map((s) => [s.slotId, s.athleteId]))
  const names = new Map(assignments.map((s) => [s.slotId, playerName(roster, s.athleteId)]))
  const players = new Map<string, string>()
  for (const s of slots) {
    const id = assigned.get(s.id)
    if (id) players.set(id, names.get(s.id) + ' · ' + positionLabels[s.position])
  }
  const controls = { conditions, players, change: (patch: Partial<Conditions>) => setConditions((c) => ({ ...c, ...patch })) }
  const own = conditions.side === 'Ours'
  const distanceId = players.has(distancePlayer) ? distancePlayer : (assignments[0]?.athleteId ?? '')
  const slotFor = (id: string | null) => assignments.find((s) => s.athleteId === id)?.slotId
  const holder = own && 'Player' in conditions.holder ? slotFor(conditions.holder.Player.id) : undefined
  const advice = new Map<string, string[]>()
  if (reply?.status === 'ready') {
    for (const s of assignments) advice.set(s.slotId, playerAdvice(reply.data, s.athleteId))
  }
  return (
    <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.45fr)_minmax(0,1fr)]">
      <section className="panel min-w-0">
        <PanelHeader title="推演战术板" description={(own ? '点选球员切换持球人。' : '点选球员设置离球距离。') +
          (conditions.lane ? '蓝色高亮表示球所在区域。' : '尚未指定球所在的区域。')} />
        <div className="space-y-3 px-3 pb-5 sm:px-5">
          <FormationBoard slots={slots} names={names} selected={(own ? holder : slotFor(distanceId)) ?? ''}
            depth={slots.some((s) => s.point.x > 50) ? 100 : 50} disabled={false}
            preview={{ lane: conditions.lane, holder, advice }}
            select={(id) => {
              const player = assigned.get(id)
              if (!player) return
              if (own) controls.change({ holder: { Player: { id: player } } })
              else selectDistancePlayer(player)
            }} />
          <p className="text-xs text-muted">⚽ 假设持球人　<span className="text-accent">↑ 增加　↓ 减少　＝ 正常</span>
            {placed && ' · 沿用演练站位'}</p>
          <DistanceControls {...controls} selected={distanceId} select={selectDistancePlayer} />
        </div>
      </section>
      <section className="panel min-w-0">
        <PanelHeader title="假设局面" action={<button type="button" className="text-sm text-accent"
          onClick={() => { setConditions(initialConditions); setPlacement(undefined); selectDistancePlayer('') }}>重置条件</button>} />
        <SceneControls {...controls} />
        <div className="px-5 pb-4">
          <button type="button" className="primary w-full" disabled={!valid || !scene || empty}
            onClick={() => setView('manual')}>演练此局面</button>
        </div>
        <div className="space-y-2 border-t border-line px-5 py-4 text-sm" aria-live="polite">
          {!valid ? <p role="alert">请先将阵型坐标调整到 0 至 100 之间。</p>
            : !scene ? <p role="alert">距离须为非负数，可留空表示未知。</p>
            : empty ? <p className="text-muted">先在「布置战术」中将助教提案加入草稿，即可查看推演结果。</p>
            : !reply ? <p role="status">正在推演…</p>
            : reply.status === 'error' ? <div role="alert">{reply.message} <button className="text-accent" onClick={retry}>重试</button></div>
            : <Findings result={reply.data} roster={roster} board={board} />}
        </div>
      </section>
    </div>
  )
}
