import { useEffect, useRef } from 'react'
import { TransferAthleteApi } from '@/apis/squad/TransferAthleteApi'
import { useCareer } from '@/layouts/career'
import type { ClubFinances } from '@/objects/finance/apiTypes/ClubFinances'
import { euros, type rounds } from '../functions/budget'
import type { Player } from '../functions/market'

interface Review {
  review: string
  setReview: (id: string) => void
}

interface Props extends Review {
  players: Player[]
  deals: Map<string, ReturnType<typeof rounds>[number]>
  available: number
  playing: boolean
  finance: ClubFinances
}

export function Signings({ review, setReview, players, deals, available, playing, finance }: Props) {
  const { team, at } = useCareer()
  const completed = finance.payments.find(p => p.buyer === team && p.revision === at.revision)
  const joined = completed && players.find(p => p.id === completed.athleteId && p.club.id === team)
  const pending = players.filter(p => deals.get(p.id)?.status === 'Accepted')
    .sort((a, b) => deals.get(b.id)!.revision - deals.get(a.id)!.revision)
  const latest = pending[0] && deals.get(pending[0].id)
  useEffect(() => {
    if (latest?.revision === at.revision || completed) window.scrollTo(0, 0)
  }, [at.revision, latest, completed])
  return <>
    {joined && completed && <section role="status" className="panel mb-4 space-y-2 p-5">
      <h2 className="font-bold text-accent">签入完成 · {joined.profile.name} 已加入一线队</h2>
      <p>已扣除 {euros(completed.feeEur)} · 剩余预算 {euros(available)}</p>
      <a className="primary" href="#/squad">查看一线队</a>
    </section>}
    {pending.map(player => <PendingSigning key={player.id} review={review} setReview={setReview} player={player} available={available}
      price={deals.get(player.id)!.priceEur} playing={playing}
      sourceCount={players.filter(p => p.club.id === player.club.id).length} />)}
  </>
}

interface PendingProps extends Review {
  player: Player
  price: number
  available: number
  playing: boolean
  sourceCount: number
}

function PendingSigning({ review, setReview, player, price, available, playing, sourceCount }: PendingProps) {
  const { team, run, busy } = useCareer()
  const dialog = useRef<HTMLDialogElement>(null)
  const name = player.profile.name
  const problem = playing ? '比赛结束后才能签入。' : sourceCount <= 11 ? '原队需保留至少 11 名球员。'
    : price > available ? '预算不足，还差 ' + euros(price - available) : ''
  useEffect(() => {
    const element = dialog.current
    if (review === player.id) element?.showModal()
    else element?.close()
  }, [review, player.id])
  async function submit() {
    if (problem || busy) return
    setReview('')
    window.scrollTo(0, 0)
    await run(send => send(write => new TransferAthleteApi({ write, athleteId: player.id, teamId: team })),
      name + ' 已签入，请在一线队安排首发和替补。')
  }
  return <section className="panel mb-4 flex flex-wrap items-center justify-between gap-3 p-5">
    <div role="status">
      <h2 className="font-bold text-accent">待签入 · {name} · {euros(price)}</h2>
      <p className="mt-1 text-sm">{player.club.name} 已接受报价。尚未扣款，确认签入后球员才会加入一线队。</p>
      {problem && <p className="text-rose-action">{problem}</p>}
    </div>
    <button className="primary" disabled={busy || !!problem}
      onClick={() => setReview(player.id)}>办理签入</button>
    <dialog ref={dialog} onCancel={() => setReview('')} aria-label={'签入 ' + name}
      className="m-auto w-full max-w-md rounded-xl border border-line bg-panel p-6 text-white backdrop:bg-black/70">
      <h2 className="text-lg font-bold">签入 {name}？</h2>
      <p className="my-3">向{player.club.name}支付 {euros(price)}，剩余预算 {euros(available - price)}。</p>
      <p className="mb-5 text-sm text-muted">确认后球员立即加入一线队，首发草稿将重排。</p>
      <div className="flex gap-2">
        <button className="secondary" onClick={() => setReview('')}>暂不签入</button>
        <button className="primary" disabled={busy || !!problem} onClick={submit}>确认签入</button>
      </div>
    </dialog>
  </section>
}
