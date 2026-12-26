import { useState } from 'react'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Board } from '@/objects/tactics/apiTypes/Board'
import type { Scene } from '@/objects/tactics/apiTypes/Scene'
import type { TacticRehearsal } from '@/objects/tactics/apiTypes/TacticRehearsal'
import type { RuleRef } from '@/objects/tactics/apiTypes/TacticPreview'
import { FindTriggerExampleApi } from '@/apis/tactics/FindTriggerExampleApi'
import { PreviewTacticRehearsalApi } from '@/apis/tactics/PreviewTacticRehearsalApi'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { playerName } from '@/ui/career/players'
import { actions, describe, targetName } from '../functions/review'
import { actionOf, isPass, sceneLabels } from '../functions/rehearsal'
import { usePlayback } from '../hooks/usePlayback'
import { RehearsalPitch } from './RehearsalPitch'
import type { TacticView } from './Situation'

interface Props {
  board: Board
  roster: Athlete[]
  query: { worldId: string; revision: number; teamId: string }
  valid: boolean
  scene: Scene | null
  manual: boolean
  setView: (view: TacticView) => void
  inspect: (scene: Scene) => void
}

export function Rehearsal(props: Props) {
  const { board, valid, setView } = props
  const empty = !board.draft.entries.some((e) => e.rules.length)
  if (!valid || empty) return <section className="panel space-y-3 p-5 text-sm">
    <p>{!valid ? '请将阵型坐标调整到 0 至 100 之间。'
      : '先添加球员动作指令，再来演练。仅设置阵型、球队参数或人数上限不会产生路线。'}</p>
    <button className="secondary" onClick={() => setView('edit')}>布置战术</button>
  </section>
  return <Selection {...props} />
}

function Selection({ board, roster, scene, query, manual, setView, inspect }: Props) {
  const [choice, select] = useState('')
  const options = board.draft.entries.flatMap((entry) => entry.rules.map((rule, index) => ({
    key: JSON.stringify([entry.id, index]), ref: { entryId: entry.id, index }, text: describe(rule, roster),
  })))
  const focus = options.find((o) => o.key === choice)?.ref ?? null
  const request = { ...query, board, focus }
  const key = JSON.stringify([request, manual, manual && scene])
  const playback = useQuery(key, async () => {
    const example = manual ? scene : (await new FindTriggerExampleApi(request).send()).scene
    if (!example) return null
    const result = await new PreviewTacticRehearsalApi({ ...request, scene: example }).send()
    return { scene: example, result }
  })
  return <div className="min-w-0 space-y-3">
    <div className="flex flex-wrap items-center gap-3">
      <div className="inline-flex rounded-xl border border-line bg-inset p-1">
        {(['rehearse', 'manual'] as const).map((mode) => (
          <button key={mode} aria-pressed={manual === (mode === 'manual')} onClick={() => setView(mode)}
            className="rounded-lg px-3 py-1.5 text-sm text-muted hover:text-white aria-pressed:bg-line aria-pressed:text-white">
            {mode === 'manual' ? '沿用局面推演' : '自动匹配局面'}
          </button>
        ))}
      </div>
      <label className="flex min-w-0 flex-[1_1_16rem] items-center gap-2 text-sm text-muted">
        <span className="shrink-0">优先演练</span>
        <select className="field min-w-0 truncate" value={choice} onChange={(e) => select(e.target.value)}>
          <option value="">整套配合</option>
          {options.map((o) => <option key={o.key} value={o.key}>{o.text}</option>)}
        </select>
      </label>
    </div>
    <QueryView query={playback}>
      {(data) => data
        ? <Playback key={key} board={board} roster={roster} inspect={inspect} focus={focus} {...data} />
        : <section className="panel space-y-3 p-5 text-sm">
            <p>{manual ? '请先修正局面中的离球距离。' :
              '当前阵容未找到能触发所选指令的示例。请检查执行人和持球人是否在场、位置与能力条件是否满足。'}</p>
            <button className="secondary" onClick={() => setView('scene')}>查看局面推演</button>
          </section>}
    </QueryView>
  </div>
}

function Playback({ board, roster, scene, result, inspect, focus }: Pick<Props, 'board' | 'roster' | 'inspect'> & {
  scene: Scene; result: TacticRehearsal; focus: RuleRef | null
}) {
  const { paths, situation } = result
  const [highlight, setHighlight] = useState<string | null>(null)
  const duration = Math.max(0, ...paths.map((p) => p.endMs)) + 500
  const { time, playing, toggle, seek, speed, setSpeed } = usePlayback(duration)
  const name = (id: string) => playerName(roster, id)
  const entry = (ref: RuleRef) => board.draft.entries.find((e) => e.id === ref.entryId)
  const highlighted = paths.find((p) => p.player === highlight)
  const missing = focus && !paths.some((p) => p.sources.some((s) => s.entryId === focus.entryId && s.index === focus.index))
  const seconds = (ms: number) => (ms / 1000).toFixed(1)
  const omitted = situation.preferences.filter((p) => p.tendency === 'Often' &&
    !paths.some((line) => line.player === p.player && actionOf(line.instruction) === p.action))
  return (
    <div className="grid items-start gap-4 lg:grid-cols-[minmax(0,1.65fr)_minmax(18rem,1fr)]">
      <section className="panel min-w-0 space-y-3 p-3">
        {paths.length > 0 && <div className="flex flex-wrap items-center gap-2 text-xs tabular-nums">
          <button className="primary min-w-20" onClick={toggle}>{playing ? 'Ⅱ 暂停' : time >= duration ? '↻ 重播' : '▶ 播放'}</button>
          <button className="secondary" onClick={() => seek(0)}>复位</button>
          <input className="min-w-14 flex-1 accent-accent" aria-label="演练进度" type="range" value={time} min={0} max={duration}
            step={1} onChange={(e) => seek(e.target.valueAsNumber)} />
          <span>{seconds(time)} / {seconds(duration)} 秒</span>
          <select className="rounded-lg border border-line bg-inset p-2 text-sm" aria-label="播放速度" value={speed}
            onChange={(e) => setSpeed(Number(e.target.value))}>
            {[0.5, 1, 1.5, 2].map((v) => <option key={v} value={v}>{v}×</option>)}
          </select>
        </div>}
        <RehearsalPitch {...{ board, scene, roster, result, time, highlight }} />
        <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
          <span className="text-accent">━━→ 跑位 / 盘带</span>
          <span className="text-sky-200">┄┄→ 传球</span>
          {paths.some(isPass) && <span className="ml-auto text-muted">示意落点，未指定接球人</span>}
        </div>
      </section>
      <section className="panel min-w-0 divide-y divide-line">
        <div className="space-y-3 p-4">
          <div className="flex items-center justify-between gap-3">
            <h2 className="font-bold">起始局面</h2>
            <button className="text-sm text-accent" onClick={() => inspect(scene)}>调整条件 →</button>
          </div>
          <div className="flex flex-wrap gap-1.5 text-sm">
            {sceneLabels(scene, name).map((label, i) => <span key={i}
              className={'rounded-md px-2 py-1 ' + (i === 0 ? 'bg-accent-soft text-accent' : 'bg-line')}>{label}</span>)}
          </div>
          {!!scene.distances.length && <details className="text-xs text-muted">
            <summary className="cursor-pointer">假设离球距离 · {scene.distances.length} 人</summary>
            <p className="mt-1">{scene.distances.map((d) => name(d.player) + ' ' + d.metres + ' 米').join('、')}</p>
          </details>}
        </div>
        <div className="space-y-2 p-4">
          <div className="flex items-baseline justify-between gap-2 pb-1">
            <h2 className="font-bold">配合路线 · {paths.length}</h2>
            {!!paths.length && <span className="text-xs text-muted">点选球员突出路线</span>}
          </div>
          {!paths.length && <p className="text-sm leading-6 text-muted">
            这个局面没有可播放的动作。只演示已生效的「多尝试」指令，请检查持球人、阶段和人数上限。
          </p>}
          {missing && <p className="text-sm text-amber-200">所选规则在此局面下未产生路线，可调整条件查看原因。</p>}
          {[...paths].sort((a, b) => a.startMs - b.startMs).map((p) => {
            const active = time >= p.startMs && time < p.endMs
            const tone = isPass(p) ? 'text-sky-200' : 'text-accent'
            const color = isPass(p) ? 'bg-sky-200' : 'bg-accent'
            const fraction = Math.min(1, Math.max(0, (time - p.startMs) / (p.endMs - p.startMs)))
            return <button key={p.player} aria-pressed={highlight === p.player}
              onClick={() => setHighlight(highlight === p.player ? null : p.player)}
              className="relative block w-full overflow-hidden rounded-xl border border-line bg-inset px-3 py-2.5 text-left hover:border-muted aria-pressed:border-accent">
              <span className="flex justify-between gap-2 text-sm font-semibold">
                <span className="truncate">{name(p.player)}</span>
                <span className={'shrink-0 ' + tone}>{actions[actionOf(p.instruction)]}</span>
              </span>
              <span className="mt-1 flex items-center justify-between gap-2 text-xs text-muted">
                <span className="truncate">{p.sources.map((s) => entry(s)?.name + ' · ' + (s.index + 1)).join('、')}</span>
                <span className={'shrink-0 tabular-nums ' + (active ? tone : '')}>
                  {active ? '执行中' : time >= p.endMs ? '完成' : seconds(p.startMs) + ' 秒启动'}
                </span>
              </span>
              <span className={'absolute bottom-0 left-0 h-0.5 ' + color} style={{ width: fraction * 100 + '%' }} />
            </button>
          })}
          {highlighted?.sources.map((ref) => {
            const rule = entry(ref)?.rules[ref.index]
            return rule && <p key={JSON.stringify(ref)} className="text-sm text-accent">{describe(rule, roster)}</p>
          })}
          {situation.constraints.map(({ limit }, i) => <p key={i} className="text-xs text-sky-200">
            {targetName(limit.group, roster)} · {actions[limit.kind]}最多 {limit.maximum} 人
          </p>)}
          {omitted.map((pref) => {
            const current = paths.find((p) => p.player === pref.player)
            return <p key={pref.player + pref.action} className="text-xs leading-5 text-muted">
              {name(pref.player)} 的「{actions[pref.action]}」未展示。
              {current ? '本轮已安排「' + actions[actionOf(current.instruction)] + '」，可切换优先演练或在一线队调整首发。'
                : '该组跑动人数已达上限。'}
            </p>
          })}
        </div>
      </section>
    </div>
  )
}
