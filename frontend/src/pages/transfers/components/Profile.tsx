import { leagueNames } from '@/pages/clubSelection/labels'
import { Negotiation } from './Negotiation'
import { quote, euros, rounds, releasedOnSale } from '../functions/budget'
import type { ClubFinances } from '@/objects/finance/apiTypes/ClubFinances'
import { priceLabel, valuation } from '../functions/valuation'
import { useState } from 'react'
import { useCareer } from '@/layouts/career'
import { TransferAthleteApi } from '@/apis/squad/TransferAthleteApi'
import type { Team } from '@/objects/squad/team/Team'
import { Crest } from '@/ui/club/Crest'
import { peers, positions, type Player } from '../functions/market'
import { Comparison } from './Comparison'

interface Props {
  onReview: () => void
  finance: ClubFinances
  player: Player
  own: Player[]
  clubs: Team[]
  playing: boolean
  sourceCount: number
}

export function Profile({ onReview, finance, player, own, clubs, playing, sourceCount }: Props) {
  const { team, busy, run } = useCareer()
  const outgoing = player.club.id === team
  const [target, setTarget] = useState(outgoing ? '' : team)
  const [confirming, confirm] = useState(false)
  const destination = clubs.find(c => c.id === target && c.id !== player.club.id)
  const value = valuation(player.id)
  const name = player.profile.name
  const history = rounds(finance, team, player.club.id, player.id)
  const accepted = history[0]?.status === 'Accepted'
  const { fee, credit, shortfall, available } = quote(finance, player.id, target, accepted ? history[0].priceEur : undefined)
  const extra = outgoing ? releasedOnSale(finance, team, fee) : 0
  const ownBudget = finance.budgets.find(b => b.teamId === team)?.availableEur ?? 0
  const balance = ownBudget + (outgoing ? credit + extra : -fee)
  const blocked = shortfall > 0 || busy || playing || sourceCount <= 11 || !destination
  async function submit() {
    if (!outgoing || blocked || !destination) return
    confirm(false)
    window.scrollTo(0, 0)
    await run(send => send(write => new TransferAthleteApi({ write, athleteId: player.id, teamId: destination.id })),
      name + ' 已加盟' + destination.name + '。请在一线队确认首发和替补。')
  }
  return (
    <section className="panel min-w-0 p-5">
      <div className="flex items-center gap-3">
        <Crest id={player.club.id} />
        <div className="min-w-0">
          <h2 className="break-words text-xl font-bold">{name}</h2>
          <p className="text-sm text-muted">{player.club.name} · {positions(player)}</p>
        </div>
      </div>
      <p className="my-3 text-sm">体能 {player.condition.fitness} · {player.available ? '可出场' : '暂不可出场'}</p>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-inset px-4 py-3">
        <div className="text-xs text-muted">参考身价
          {value && <time className="mt-1 block" dateTime={value.date}>估值于 {value.date}</time>}
        </div>
        <strong className="text-xl text-accent">{priceLabel(player.id)}</strong>
      </div>
      {outgoing && <select className="field mb-3" aria-label="转入球队" value={target} disabled={busy}
        onChange={e => { setTarget(e.target.value); confirm(false) }}>
        <option value="">选择转入球队</option>
        {clubs.filter(c => c.id !== team).map(c => <option key={c.id} value={c.id}>{c.marketLeague && leagueNames[c.marketLeague] + ' · '}{c.name}</option>)}
      </select>}
      {sourceCount <= 11 && <p className="mb-2 text-sm text-rose-action">原队需保留至少 11 名球员。</p>}
      {!outgoing && <Negotiation player={player} history={history} available={ownBudget}
        reference={fee} salePercent={finance.salePercent} blocked={playing || sourceCount <= 11} />}
      {(outgoing || accepted) && <>
        <div className="mb-3 space-y-1 text-sm">
          {extra > 0 && <p>同时解锁董事会拨款 {euros(extra)}</p>}
          <p>{accepted ? '协议转会费' : value ? '按参考身价成交' : '未估值球员统一费用'} · {euros(fee)}</p>
          {outgoing && <p>返还预算 {euros(credit)}{destination && ' · 买方可用 ' + euros(available)}</p>}
          {destination?.marketLeague && <p className="text-xs text-muted">买方年度预算按开局阵容总身价的 10% 估算，最低 €500 万，最高 €1.5 亿。</p>}
          {destination && (shortfall > 0
            ? <p className="text-rose-action">{outgoing ? '买方' : '本队'}预算不足，还差 {euros(shortfall)}</p>
            : <p className="text-accent">交易后本队预算 {euros(balance)}</p>)}
        </div>
        {accepted ? <button className="primary w-full" disabled={blocked}
          onClick={onReview}>
          办理签入</button> : confirming && destination ? <div className="rounded-xl border border-accent/40 bg-inset p-4">
          <p className="font-bold">{player.club.name} → {destination.name}</p>
          <p className="my-3 text-sm text-muted">确认后，{name} 将立即转会并写入存档。本队预算将增加 {euros(credit + extra)}，首发草稿将重排。</p>
          <div className="flex gap-2">
            <button className="primary" disabled={blocked} onClick={submit}>确认转出</button>
            <button className="secondary" onClick={() => confirm(false)}>取消</button>
          </div>
        </div> : <button className="primary w-full" disabled={blocked} onClick={() => confirm(true)}>转出球员</button>}
      </>}
      <Comparison player={player} choices={peers(player, own)} />
    </section>
  )
}
