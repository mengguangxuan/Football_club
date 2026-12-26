import { useCareer } from '@/layouts/career'
import { advanceCalendar } from '@/layouts/advanceCalendar'
import { useState } from 'react'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Board } from '@/objects/tactics/apiTypes/Board'
import type { Scene } from '@/objects/tactics/apiTypes/Scene'
import type { TacticRehearsal } from '@/objects/tactics/apiTypes/TacticRehearsal'
import type { PracticeDecision } from '@/objects/matches/apiTypes/PracticeDecision'
import { FindTriggerExampleApi } from '@/apis/tactics/FindTriggerExampleApi'
import { PreviewTacticRehearsalApi } from '@/apis/tactics/PreviewTacticRehearsalApi'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { shirtName } from '@/ui/career/players'
import { actions, describe } from '../functions/review'
import { sceneLabels } from '../functions/rehearsal'
import { advance, defaultScene, frameAt, initialFrame, initialStage, playerIds, setupFor,
  stageEdit, type Placement, type StageEdit } from '../functions/staging'
import { usePlayback } from '../hooks/usePlayback'
import { RehearsalPitch } from './RehearsalPitch'
import type { TacticView } from './Situation'

interface Props {
  opening: Board
  roster: Athlete[]
  query: { worldId: string; revision: number; teamId: string }
  valid: boolean
  scene: Scene | null
  manual: boolean
  setView: (view: TacticView) => void
  placement?: Omit<Placement, 'scene'>
  place: (next: Placement, view: 'scene' | 'manual') => void
}

const tab = 'rounded-lg px-3 py-1.5 text-sm text-muted hover:text-white aria-pressed:bg-line aria-pressed:text-white'
const seconds = (ms: number) => (ms / 1000).toFixed(1)

export function Rehearsal(props: Props) {
  const { opening, valid, setView } = props
  const ids = playerIds(opening)
  if (!valid || ids.length !== 11 || ids.some((id) => !id)) return <section className="panel space-y-3 p-5 text-sm">
    <p>{!valid ? '请将阵型坐标调整到 0 至 100 之间。' : '请先在一线队排好 11 名首发。'}</p>
    <button className="secondary" onClick={() => setView('edit')}>布置战术</button>
  </section>
  return <Selection {...props} />
}

function Selection(props: Props) {
  const { opening: board, roster, scene, placement, query, manual, setView } = props
  const [choice, select] = useState('')
  const [mode, setMode] = useState<Mode>('current')
  const options = board.draft.entries.flatMap((entry) => entry.rules.map((rule, index) => ({
    key: JSON.stringify([entry.id, index]), ref: { entryId: entry.id, index }, text: describe(rule, roster),
  })))
  const focus = options.find((o) => o.key === choice)?.ref ?? null
  const request = { ...query, board, focus }
  const key = JSON.stringify([query.worldId, query.teamId, board, focus, manual, manual && scene, manual && placement])
  const search = useQuery(key, async () => {
    if (manual || !options.length) return null
    return (await new FindTriggerExampleApi(request).send()).scene
  })
  function render(example: Scene | null) {
    const start = example ?? defaultScene(board)
    const settled = 'Ours' in start.possession && start.possession.Ours.phase === 'Settled'
    const layout = !manual && settled && board.draft.formation.slots.every((s) => s.point.x <= 50)
      ? { ...board, draft: { ...board.draft, formation: advance(board.draft.formation) } } : board
    const stage = initialStage(layout, start, manual ? placement : undefined)
    return <>
      {!manual && options.length > 0 && !example && <p className="text-sm text-amber-200">
        未找到匹配的局面，已摆好中场转换。可点选持球人再试。
      </p>}
      <Playback key={key} {...props} stage={stage} mode={mode} setMode={setMode} />
    </>
  }
  return <div className="min-w-0 space-y-3">
    <div className="flex flex-wrap items-center gap-3">
      <div className="inline-flex rounded-xl border border-line bg-inset p-1">
        {(['rehearse', 'manual'] as const).map((view) => (
          <button key={view} aria-pressed={manual === (view === 'manual')} onClick={() => setView(view)} className={tab}>
            {view === 'manual' ? '手动摆位' : '自动匹配局面'}
          </button>
        ))}
      </div>
      {!manual && !!options.length && <label className="flex min-w-0 flex-[1_1_16rem] items-center gap-2 text-sm text-muted">
        <span className="shrink-0">按指令选起点</span>
        <select className="field min-w-0 truncate" value={choice} onChange={(e) => select(e.target.value)}>
          <option value="">整套配合</option>
          {options.map((o) => <option key={o.key} value={o.key}>{o.text}</option>)}
        </select>
      </label>}
      {manual && <span className="text-sm text-muted">临时站位不会改变首发和阵型</span>}
    </div>
    {manual ? scene ? render(scene) : <button className="secondary" onClick={() => setView('scene')}>修正离球距离</button>
      : <QueryView query={search}>{render}</QueryView>}
  </div>
}

function decisionLabel(d: PracticeDecision) {
  const action = d.action ? actions[d.action] : ''
  switch (d.stage) {
    case 'Started': return '启动' + action
    case 'PassTouch': return '传球出脚'
    case 'ShotOrClearance': return '射门或解围'
    case 'PassScore': return action + '候选评分调整'
    case 'PassThreshold': return '传带选择阈值调整'
  }
}

type Mode = 'current' | 'baseline'

function Playback({ opening, query, roster, place, stage, mode, setMode }: Props & {
  stage: Placement; mode: Mode; setMode: (next: Mode) => void
}) {
  const { at, team, busy, run: commit } = useCareer()
  const [cache, save] = useState<Partial<Record<Mode, TacticRehearsal>>>({})
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  const [highlight, setHighlight] = useState<number | null>(null)
  const result = cache[mode]
  const replay = result?.replay
  const ids = playerIds(opening)
  const frames = replay?.frames ?? [initialFrame(stage, ids)]
  const duration = frames[frames.length - 1].ms
  const { time, playing, toggle, seek, speed, setSpeed, playFromStart } = usePlayback(duration)
  const frame = frameAt(frames, time)
  const { scene } = stage
  const p = scene.possession
  const phase = 'Ours' in p ? p.Ours.phase : 'Theirs' in p ? p.Theirs.phase : null
  const missing = frames[0].owner === -1 ? '请点选一名持球人' : !phase ? '请选择攻防阶段' :
    !scene.score ? '请在「调整条件」中指定比分' : ''
  const name = (id: string) => shirtName(roster, id)
  const possession = frame.owner === 0 ? name(ids[frame.holder]) + ' 持球' : frame.owner === 1
    ? '陪练 ' + (frame.holder + 1) + ' 持球' : '无人控球'
  const decisions = replay?.decisions.filter((d) => d.ms <= time).reverse() ?? []
  const forwards = opening.draft.formation.slots.flatMap((s, i) =>
    s.position === 'Striker' || s.position === 'Winger' ? [i] : [])
  const depth = (variant: Mode) => {
    const samples = cache[variant]?.replay.frames
    if (!samples || time > samples[samples.length - 1].ms) return null
    const at = frameAt(samples, time)
    return at.players.map((p, i) => (p.x - samples[0].players[i].x) * 1.1)
  }
  const current = depth('current')
  const baseline = depth('baseline')
  const metres = (m?: number) => m == null ? '—' : (m >= .05 ? '+' : '') + (Math.abs(m) < .05 ? 0 : m).toFixed(1)
  const locked = playing || pending
  async function run() {
    setError('')
    setPending(true)
    try {
      const ok = await commit(async send => {
        const next = await new PreviewTacticRehearsalApi({ ...query, board: opening, scene,
          setup: setupFor(stage, mode === 'current') }).send()
        const elapsed = await advanceCalendar(at, team, 'practice', send)
        save((prev) => ({ ...prev, [mode]: next }))
        return elapsed
      }, '演练完成。')
      if (ok) playFromStart()
      else setError('演练未完成，请查看页面顶部提示。')
    } catch (err) {
      setError(err instanceof Error ? err.message : '演练失败，请重试。')
    } finally {
      setPending(false)
    }
  }
  function edit(action: StageEdit) {
    place(stageEdit(opening, stage, frames, time, action), 'manual')
  }
  function switchPhase(next: 'Transition' | 'Settled') {
    const possession = 'Ours' in p ? { Ours: { ...p.Ours, phase: next } }
      : 'Theirs' in p ? { Theirs: { ...p.Theirs, phase: next } } : p
    place({ ...stage, scene: { ...scene, possession } }, 'manual')
  }
  return (
    <div className="grid items-start gap-4 lg:grid-cols-[minmax(0,1.65fr)_minmax(18rem,1fr)]">
      <section className="panel min-w-0 space-y-3 p-3">
        <div className="flex flex-wrap items-center gap-2 text-xs tabular-nums">
          {replay ? <>
            <button className="primary min-w-20" onClick={toggle}>{playing ? 'Ⅱ 暂停' : time >= duration ? '↻ 重播' : '▶ 播放'}</button>
            <button className="secondary" onClick={() => seek(0)}>复位</button>
            <input className="min-w-14 flex-1 accent-accent" aria-label="演练进度" type="range" value={time} min={0}
              max={duration} step={1} onChange={(e) => seek(e.target.valueAsNumber)} />
            <span>{seconds(time)} / {seconds(duration)} 秒</span>
            <select className="rounded-lg border border-line bg-inset p-2 text-sm" aria-label="播放速度" value={speed}
              onChange={(e) => setSpeed(Number(e.target.value))}>
              {[0.5, 1, 1.5, 2].map((v) => <option key={v} value={v}>{v}×</option>)}
            </select>
          </> : <>
            <button className="primary" disabled={pending || busy || !!missing} onClick={run}>{pending ? 'GRF 推演中…' : '运行演练'}</button>
            <span className="text-muted">每次 5 分钟</span>
            <span role="status" className={missing ? 'text-amber-200' : 'text-muted'}>
              {missing || (pending ? '正在计算双方跑动与球路' : '11 对 11 · 最多 8 秒 · 死球即停')}
            </span>
          </>}
        </div>
        {error && <p role="alert" className="text-sm text-amber-200">{error}</p>}
        <div className="flex flex-wrap items-center gap-2 text-xs text-muted">
          <button className="rounded-lg border border-line px-2 py-1.5 text-accent hover:border-accent"
            disabled={locked} onClick={() => edit({ kind: 'advance' })}>前场站位</button>
          <button className="rounded-lg border border-line px-2 py-1.5 text-white hover:border-muted"
            disabled={locked} onClick={() => edit({ kind: 'reset' })}>还原站位</button>
          <span>{playing ? '暂停后可以从当前帧摆位' : time > 0 ? '拖动球员，从这一帧重新演练' : '拖动双方球员摆位，点选切换持球人'}</span>
        </div>
        <RehearsalPitch board={opening} {...{ roster, frames, frame, highlight, edit, locked }} />
        <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
          <span className="text-accent">● 我方</span><span className="text-[#ff9b8d]">● 陪练</span>
          <span className="text-sky-200">┄┄ 球路</span><span className="ml-auto">{possession}</span>
          {replay && time >= duration && <span className="text-accent">
            {{ Time: '演练结束', Goal: '进球', Stoppage: '死球' }[replay.outcome]}
          </span>}
        </div>
      </section>
      <section className="panel min-w-0 divide-y divide-line">
        <div className="space-y-3 p-4">
          <div className="flex items-center justify-between gap-3">
            <h2 className="font-bold">起始局面</h2>
            <button className="text-sm text-accent" disabled={pending} onClick={() => place(stage, 'scene')}>调整条件 →</button>
          </div>
          <div className="flex flex-wrap gap-1.5 text-sm">
            {sceneLabels(scene, name).map((label, i) => <span key={i}
              className={'rounded-md px-2 py-1 ' + (i === 0 ? 'bg-accent-soft text-accent' : 'bg-line')}>{label}</span>)}
          </div>
          {('Ours' in p || 'Theirs' in p) && <div className="flex gap-1 rounded-xl bg-inset p-1">
            {(['Transition', 'Settled'] as const).map((v) =>
              <button key={v} disabled={locked} aria-pressed={v === phase} onClick={() => switchPhase(v)} className={tab + ' flex-1'}>
                {(v === 'Transition' ? '转换' : '阵地') + ('Ours' in p ? '进攻' : '防守')}
              </button>)}
          </div>}
        </div>
        <div className="space-y-2 p-4">
          <h2 className="font-bold">同一局面对照</h2>
          <div className="flex gap-1 rounded-xl bg-inset p-1">
            {(['current', 'baseline'] as const).map((v) => <button key={v} className={tab + ' flex-1'}
              aria-pressed={mode === v} disabled={pending} onClick={() => {
                const other = cache[v]?.replay.frames
                if (v !== mode) {
                  seek(other ? Math.min(time, other[other.length - 1].ms) : 0)
                  setMode(v)
                  setError('')
                }
              }}>{v === 'current' ? '当前战术' : '无个人指令'}</button>)}
          </div>
          <p className="text-xs leading-5 text-muted">两次沿用相同的站位、球队参数和随机种子。陪练与我方能力相同，使用默认战术。</p>
        </div>
        {!!forwards.length && <div className="space-y-2 p-4">
          <div className="flex items-center justify-between gap-2">
            <h2 className="font-bold">锋线纵向移动</h2>
            <span className="text-xs text-muted">+ 前移　− 后移</span>
          </div>
          <div className="grid grid-cols-[1fr_5rem_5rem] text-right text-xs text-muted">
            <span className="text-left">距起点（米）</span><span>当前战术</span><span>无个人指令</span>
          </div>
          {forwards.map((i) => <button key={i} aria-pressed={highlight === i}
            onClick={() => setHighlight(highlight === i ? null : i)}
            className="grid w-full grid-cols-[minmax(0,1fr)_5rem_5rem] text-right text-sm tabular-nums hover:text-accent aria-pressed:text-accent">
            <span className="truncate text-left">{name(ids[i])}</span>
            <span className={mode === 'current' ? 'text-accent' : 'text-muted'}>{metres(current?.[i])}</span>
            <span className={mode === 'baseline' ? 'text-accent' : 'text-muted'}>{metres(baseline?.[i])}</span>
          </button>)}
        </div>}
        <div className="space-y-2 p-4">
          <h2 className="font-bold">我方决策</h2>
          {mode === 'current' && result && <p className="text-xs text-muted">
            开始时满足 {result.situation.evaluations.filter((e) => e.status === 'Matched').length} 项球员条件。评分变化只影响选择。
          </p>}
          {!decisions.length && <p className="text-sm leading-6 text-muted">{replay
            ? '此刻还没有记录到指令响应或传球出脚。' : '运行后可查看球员何时启动、何时出脚。无人接到指令时，GRF 也会自主跑位。'}</p>}
          <div className="max-h-56 space-y-1 overflow-auto">
            {decisions.map((d, i) => <button key={decisions.length - i}
              onClick={() => { seek(d.ms); setHighlight(d.player) }}
              className="flex w-full items-center gap-2 rounded-lg bg-inset px-2 py-2 text-left text-xs hover:bg-line">
              <span className="tabular-nums text-muted">{(d.ms / 1000).toFixed(2)} 秒</span>
              <span className="min-w-0 flex-1 truncate">{name(ids[d.player])}</span>
              <span className={d.stage === 'PassScore' || d.stage === 'PassThreshold' ? 'text-muted' : 'text-accent'}>
                {decisionLabel(d)}
              </span>
            </button>)}
          </div>
        </div>
      </section>
    </div>
  )
}
