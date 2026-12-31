import { useState } from 'react'
import { GetRotationOverviewApi } from '@/apis/squad/GetRotationOverviewApi'
import { GetSharedPlayingTimeApi } from '@/apis/matches/GetSharedPlayingTimeApi'
import { read, useCareer } from '@/layouts/career'
import type { SharedPlayingTime } from '@/objects/matches/apiTypes/SharedPlayingTime'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { shirtName, type SquadPlayer } from '@/ui/career/players'
import { duration, rotationWindow } from '../functions/rotation'
import { RotationList } from './RotationList'

export function RotationPanel({ roster }: { roster: SquadPlayer[] }) {
  const [open, setOpen] = useState(false)
  return (
    <section aria-label="轮换与出场" className="panel mb-4">
      <button type="button" aria-expanded={open} onClick={() => setOpen(!open)}
        className="flex w-full flex-wrap items-center justify-between gap-2 p-4 text-left">
        <strong>轮换与出场</strong>
        <span className="text-sm text-accent">{open ? '收起' : '查看出场负荷与搭档时间'}</span>
      </button>
      {open && <Overview roster={roster} />}
    </section>
  )
}

function Overview({ roster }: { roster: SquadPlayer[] }) {
  const { at, team } = useCareer()
  const [days, setDays] = useState(30)
  const [ids, setIds] = useState<string[]>([])
  const [fewest, setFewest] = useState(false)
  const request = { ...read(at), teamId: team, ...rotationWindow(at.instant, days) }
  const query = useQuery(JSON.stringify(request), () => new GetRotationOverviewApi(request).send())
  return (
    <div className="space-y-3 px-4 pb-4 text-sm">
      <div className="flex flex-wrap items-center gap-2">
        {[14, 30, 90].map(n => <button key={n} type="button" aria-pressed={days === n}
          className={days === n ? 'primary' : 'secondary'} onClick={() => setDays(n)}>近 {n} 天</button>)}
        <button type="button" className="secondary ml-auto" onClick={() => setFewest(!fewest)}>
          出场时间 {fewest ? '↑ 少到多' : '↓ 多到少'}
        </button>
      </div>
      <p className="text-xs text-muted">统计本队已结束的比赛。点姓名查看逐场记录、体能和队籍。勾选 2–11 人比较共同在场时间。</p>
      {ids.length > 0 && <div className="rounded-lg bg-inset p-3">
        <button type="button" className="float-right ml-3 text-xs text-accent" onClick={() => setIds([])}>清空选择</button>
        <p className="mb-1 text-xs text-muted">{ids.map(id => shirtName(roster, id)).join(' / ')}</p>
        {ids.length < 2 ? '再选择一名搭档' : <Shared ids={ids} days={days} />}
      </div>}
      <QueryView query={query}>{rows =>
        <RotationList rows={[...rows].sort((a, b) => (fewest ? 1 : -1) * (a.playedMs - b.playedMs))}
          roster={roster} ids={ids} days={days} toggle={id =>
            setIds(ids.includes(id) ? ids.filter(x => x !== id) : [...ids, id])} />
      }</QueryView>
    </div>
  )
}

function Shared({ ids, days }: { ids: string[]; days: number }) {
  const { at, team } = useCareer()
  const request = { ...read(at), teamId: team, ids, ...rotationWindow(at.instant, days) }
  const query = useQuery(JSON.stringify(request), () => new GetSharedPlayingTimeApi(request).send())
  return <QueryView query={query}>{result => <SharedSummary result={result} />}</QueryView>
}

export function SharedSummary({ result }: { result: SharedPlayingTime }) {
  const { sharedMs, intervals, knownGames, missingGames, outsideSquad } = result
  return (
    <div aria-live="polite">
      <strong className="text-accent">{knownGames
        ? '共同在场 ' + duration(sharedMs) + ' · ' + intervals.length + ' 场'
        : '暂无可核实的共同在场记录'}</strong>
      <p className="mt-1 text-xs text-muted">可核实 {knownGames} 场 · 缺记录 {missingGames} 场 · 未同时在队 {outsideSquad} 场</p>
    </div>
  )
}
