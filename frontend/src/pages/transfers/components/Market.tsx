import { Signings } from './Signings'
import { leagueNames } from '@/pages/clubSelection/labels'
import { Listings } from './Listings'
import { useMemo, useState } from 'react'
import type { useMarketFilters } from '../hooks/useMarketFilters'
import { useCareer } from '@/layouts/career'
import { positionLabels } from '@/ui/career/players'
import { abilityLabels } from '@/ui/career/abilityLabels'
import { filterPlayers, tabs, type MarketSort, type Tab } from '../functions/market'
import type { loadMarket } from '../functions/loadMarket'
import { Budget } from './Budget'
import { feeFor, rounds } from '../functions/budget'
import { Profile } from './Profile'

type Props = Awaited<ReturnType<typeof loadMarket>> & {
  filters: ReturnType<typeof useMarketFilters>
  tab: Tab
  setTab: (tab: Tab) => void
  saved: string[]
  toggle: (id: string) => void
}

export function Market({ filters, players, clubs, finance, playing, tab, setTab, saved, toggle }: Props) {
  const { team } = useCareer()
  const [review, setReview] = useState('')
  const { name, setName, league, setLeague, club, setClub, position, setPosition, metric, setMetric, within, limit, id, select } = filters
  const others = clubs.filter(c => c.id !== team && (!league || (c.marketLeague ?? 'PremierLeague') === league))
  const own = players.filter(p => p.club.id === team)
  const available = finance.budgets.find(b => b.teamId === team)?.availableEur ?? 0
  const deals = useMemo(() => new Map(players.flatMap(p => {
    const last = rounds(finance, team, p.club.id, p.id)[0]
    return last ? [[p.id, last] as const] : []
  })), [players, finance, team])
  const negotiating = players.filter(p => deals.has(p.id) && deals.get(p.id)?.status !== 'Accepted')
  const pool = within ? players.filter(p => {
    const d = deals.get(p.id)
    return (d?.status === 'Accepted' ? d.priceEur : feeFor(finance, p.id)) <= available
  }) : players
  const rows = filterPlayers(pool, team, tab, saved, name, club, position, metric, league)
  const selected = rows.find(p => p.id === id) ?? rows[0]
  function reset(next: Tab) {
    setTab(next)
    setLeague('')
    setName('')
    setClub('')
    setPosition('')
    select('')
    limit(false)
  }
  return <>
    <Signings review={review} setReview={setReview} players={players} deals={deals} available={available} playing={playing} finance={finance} />
    <Budget playing={playing} finance={finance} team={team} clubs={clubs} players={players} />
    <div className="mb-4 flex flex-wrap items-center gap-2">
      {(Object.keys(tabs) as Tab[]).map(t =>
        <button key={t} aria-pressed={tab === t} className={tab === t ? 'primary' : 'secondary'}
          onClick={() => reset(t)}>{tabs[t]}</button>)}
      {tab !== 'outgoing' && <label className="flex items-center gap-2 text-sm">
        <input type="checkbox" className="accent-accent" checked={within} onChange={e => limit(e.target.checked)} />
        仅看预算内（协议价或参考价）</label>}
      <a href="#/squad" className="ml-auto text-sm font-semibold text-accent">一线队 · {own.length} 人 →</a>
    </div>
    {negotiating.length > 0 && <div className="mb-4 flex flex-wrap items-center gap-2 text-sm">
      继续谈判
      {negotiating.map(p => <button className="secondary" key={p.id}
        onClick={() => { reset('market'); select(p.id) }}>{p.profile.name}</button>)}
    </div>}
    {playing && <p className="mb-4 text-rose-action">比赛进行中，完赛后可以办理转会。</p>}
    <div className="grid items-start gap-5 xl:grid-cols-[minmax(0,1.35fr)_minmax(360px,1fr)]">
      <section className="panel min-w-0 overflow-hidden">
        {tab !== 'outgoing' && clubs.some(c => c.marketLeague) &&
          <div className="flex flex-wrap gap-2 px-4 pt-4" aria-label="联赛筛选">
            {Object.entries({ '': '全部联赛', ...leagueNames }).map(([key, label]) =>
              <button key={key} className={league === key ? 'primary' : 'secondary'} aria-pressed={league === key}
                onClick={() => { setLeague(key); setClub(''); select('') }}>{label}</button>)}
          </div>}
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
        <Listings key={JSON.stringify([tab, name, league, club, position, metric, within])}
          rows={rows} metric={metric} tab={tab} saved={saved} toggle={toggle} selected={selected} select={select} />
      </section>
      {selected && <Profile onReview={() => setReview(selected.id)} key={selected.id} finance={finance} player={selected} own={own} clubs={clubs} playing={playing}
        sourceCount={players.filter(p => p.club.id === selected.club.id).length} />}
    </div>
  </>
}
