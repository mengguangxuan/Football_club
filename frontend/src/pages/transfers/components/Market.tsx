import { priceLabel } from '../functions/valuation'
import { useState } from 'react'
import { useCareer } from '@/layouts/career'
import { positionLabels } from '@/ui/career/players'
import { abilityLabels } from '@/ui/career/abilityLabels'
import { Crest } from '@/ui/club/Crest'
import { filterPlayers, points, positions, tabs, type MarketSort, type Tab } from '../functions/market'
import type { loadMarket } from '../functions/loadMarket'
import { Profile } from './Profile'

type Props = Awaited<ReturnType<typeof loadMarket>> & {
  tab: Tab
  setTab: (tab: Tab) => void
  saved: string[]
  toggle: (id: string) => void
}

export function Market({ players, clubs, playing, tab, setTab, saved, toggle }: Props) {
  const { team } = useCareer()
  const [name, setName] = useState('')
  const [club, setClub] = useState('')
  const [position, setPosition] = useState('')
  const [metric, setMetric] = useState<MarketSort>('expensive')
  const [id, select] = useState('')
  const others = clubs.filter(c => c.id !== team)
  const own = players.filter(p => p.club.id === team)
  const rows = filterPlayers(players, team, tab, saved, name, club, position, metric)
  const selected = rows.find(p => p.id === id) ?? rows[0]
  function reset(next: Tab) {
    setTab(next)
    setName('')
    setClub('')
    setPosition('')
    select('')
  }
  return <>
    <div className="mb-4 flex flex-wrap items-center gap-2">
      {(Object.keys(tabs) as Tab[]).map(t =>
        <button key={t} aria-pressed={tab === t} className={tab === t ? 'primary' : 'secondary'}
          onClick={() => reset(t)}>{tabs[t]}</button>)}
      <a href="#/squad" className="ml-auto text-sm font-semibold text-accent">一线队 · {own.length} 人 →</a>
    </div>
    {playing && <p className="mb-4 text-rose-action">比赛进行中，完赛后可以办理转会。</p>}
    <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.35fr)_minmax(360px,1fr)]">
      <section className="panel min-w-0 overflow-hidden">
        <div className="grid gap-2 p-4 sm:grid-cols-2">
          <input className="field" type="search" placeholder="搜索球员姓名" aria-label="搜索球员姓名"
            value={name} onChange={e => setName(e.target.value)} />
          {tab !== 'outgoing' && <select className="field" aria-label="所属球队" value={club} onChange={e => setClub(e.target.value)}>
            <option value="">全部球队</option>
            {others.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>}
          <select className="field" aria-label="场上位置" value={position} onChange={e => setPosition(e.target.value)}>
            <option value="">全部位置</option>
            {Object.entries(positionLabels).map(([k,v]) => <option key={k} value={k}>{v}</option>)}
          </select>
          <select className="field" aria-label="排序方式" value={metric} onChange={e => setMetric(e.target.value as MarketSort)}>
            <option value="expensive">参考身价 · 从高到低</option>
            <option value="affordable">参考身价 · 从低到高</option>
            {Object.entries(abilityLabels).map(([k,v]) => <option key={k} value={k}>{v} · 从高到低</option>)}
          </select>
        </div>
        <div className="flex justify-between bg-inset px-5 py-2 text-xs text-muted">
          <span>{rows.length} 名球员 {tab === 'saved' && '· 关注仅保存在本机'}</span>
          <button onClick={() => reset(tab)}>清空筛选</button>
        </div>
        <div key={JSON.stringify([tab, name, club, position, metric])} className="max-h-[36vh] overflow-y-auto xl:max-h-[56vh]">
          {!selected && <p className="p-6 text-sm text-muted">{tab === 'saved' && !saved.length
            ? '在转会市场点击 ☆，把感兴趣的球员加入这里。' : '没有匹配的球员。'}</p>}
          {rows.map(p => <div key={p.id} className={`flex items-center border-t border-line pr-2 ${p === selected ? 'bg-accent-soft' : 'hover:bg-inset'}`}>
            <button aria-pressed={p === selected} onClick={() => select(p.id)}
              className="flex min-w-0 flex-1 items-center gap-3 p-3 text-left text-sm">
              <Crest id={p.club.id} size="sm" />
              <span className="min-w-0 flex-1"><strong className="block truncate">{p.profile.name}</strong>
                <span className="block truncate text-xs text-muted">{p.club.name} · {positions(p)}</span></span>
              <span className="shrink-0 text-right text-sm font-semibold tabular-nums text-accent">
                {metric === 'expensive' || metric === 'affordable' ? priceLabel(p.id) : <>{points(p, metric)}
                <small className="block text-xs text-muted">{abilityLabels[metric]}</small></>}
              </span>
            </button>
            {tab !== 'outgoing' && <button className="p-2 text-xl text-accent" aria-label={'关注 ' + p.profile.name}
              aria-pressed={saved.includes(p.id)} onClick={() => toggle(p.id)}>{saved.includes(p.id) ? '★' : '☆'}</button>}
          </div>)}
        </div>
        <p className="border-t border-line px-4 py-3 text-xs leading-5 text-muted">
          参考身价来自 <a className="underline" href="https://www.kaggle.com/datasets/minmaxer/transfermarkt-player-market-values-2026-11" target="_blank" rel="noreferrer">minmaxer · Transfermarkt</a>
          （2026 年 11 月快照，已筛选并匹配球员） · <a className="underline" href="https://creativecommons.org/licenses/by/4.0/" target="_blank" rel="noreferrer">CC BY 4.0</a>
        </p>
      </section>
      {selected && <Profile key={selected.id} player={selected} own={own} clubs={clubs} playing={playing}
        sourceCount={players.filter(p => p.club.id === selected.club.id).length} />}
    </div>
  </>
}
