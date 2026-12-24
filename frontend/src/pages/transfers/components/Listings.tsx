import { useState } from 'react'
import { leagueNames } from '@/pages/clubSelection/labels'
import { priceLabel } from '../functions/valuation'
import { Crest } from '@/ui/club/Crest'
import { abilityLabels } from '@/ui/career/abilityLabels'
import { points, positions, type MarketSort, type Player, type Tab } from '../functions/market'

interface Props {
  rows: Player[]
  selected?: Player
  metric: MarketSort
  tab: Tab
  saved: string[]
  toggle: (id: string) => void
  select: (id: string) => void
}

export function Listings({ rows, selected, metric, tab, saved, toggle, select }: Props) {
  const [limit, show] = useState(80)
  return <>
    <div className="max-h-[36vh] overflow-y-auto xl:max-h-[56vh]">
      {!selected && <p className="p-6 text-sm text-muted">{tab === 'saved' && !saved.length
        ? '在转会市场点击 ☆，把感兴趣的球员加入这里。' : '没有匹配的球员。'}</p>}
      {rows.slice(0, limit).map(p => <div key={p.id} className={`flex items-center border-t border-line pr-2 ${p === selected ? 'bg-accent-soft' : 'hover:bg-inset'}`}>
        <button aria-pressed={p === selected} onClick={() => select(p.id)}
          className="flex min-w-0 flex-1 items-center gap-3 p-3 text-left text-sm">
          <Crest id={p.club.id} size="sm" />
          <span className="min-w-0 flex-1"><strong className="block truncate">{p.profile.name}</strong>
            <span className="block truncate text-xs text-muted">{p.club.marketLeague && leagueNames[p.club.marketLeague] + ' · '}{p.club.name} · {positions(p)}</span></span>
          <span className="shrink-0 text-right text-sm font-semibold tabular-nums text-accent">
            {metric === 'expensive' || metric === 'affordable' ? priceLabel(p.id) : <>{points(p, metric)}
            <small className="block text-xs text-muted">{abilityLabels[metric]}</small></>}
          </span>
        </button>
        {tab !== 'outgoing' && <button className="p-2 text-xl text-accent" aria-label={'关注 ' + p.profile.name}
          aria-pressed={saved.includes(p.id)} onClick={() => toggle(p.id)}>{saved.includes(p.id) ? '★' : '☆'}</button>}
      </div>)}
      {limit < rows.length && <button className="secondary w-full" onClick={() => show(limit + 80)}>
        加载更多 · 剩余 {rows.length - limit} 人</button>}
    </div>
    <p className="border-t border-line px-4 py-3 text-xs leading-5 text-muted">
      参考身价来自 <a className="underline" href="https://www.kaggle.com/datasets/minmaxer/transfermarkt-player-market-values-2026-11" target="_blank" rel="noreferrer">minmaxer · Transfermarkt</a>
      （2026 年 11 月快照，已筛选并匹配球员） · <a className="underline" href="https://creativecommons.org/licenses/by/4.0/" target="_blank" rel="noreferrer">CC BY 4.0</a>
    </p>
  </>
}
