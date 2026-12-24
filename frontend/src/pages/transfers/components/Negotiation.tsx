import { useState } from 'react'
import { useCareer } from '@/layouts/career'
import { NegotiateTransferApi } from '@/apis/finance/NegotiateTransferApi'
import { euros, type rounds } from '../functions/budget'
import type { Player } from '../functions/market'

interface Props {
  player: Player
  history: ReturnType<typeof rounds>
  available: number
  reference: number
  blocked: boolean
}

const labels = { Asking: '卖方要价', Counter: '卖方还价', Rejected: '报价被拒 · 维持要价', Accepted: '卖方已接受' }

export function Negotiation({ player, history, available, reference, blocked }: Props) {
  const { team, run, busy } = useCareer()
  const last = history[0]
  const max = Math.min(available, last?.priceEur ?? reference)
  const [amount, setAmount] = useState(String(Math.min(max, reference)))
  const [reason, setReason] = useState('')
  const [pending, setPending] = useState(false)
  const offerEur = last ? Number(amount) : null
  const valid = offerEur === null || (Number.isSafeInteger(offerEur) && offerEur > 0 && offerEur <= max)
  async function submit() {
    setPending(true)
    await run(send => send(write => new NegotiateTransferApi({
      write, teamId: team, seller: player.club.id, athleteId: player.id, offerEur, reason,
    })), player.club.name + ' 已回复。')
    setPending(false)
  }
  return <div className="mb-4 space-y-3 text-sm">
    {last && <div className="space-y-2 rounded-xl bg-inset p-3">
      <strong className="text-accent">{labels[last.status]} · {euros(last.priceEur)}</strong>
      <p className="break-words">{last.ai ? 'AI' : '本地规则'} · {last.reply}</p>
      <details>
        <summary className="cursor-pointer text-muted">谈判记录（{history.length}）</summary>
        {history.map(d => <div key={d.revision} className="mt-2 break-words border-t border-line pt-2">
          <p>我方 · {d.offerEur ? euros(d.offerEur) : '询价'} {d.reason}</p>
          <p>{labels[d.status]} {euros(d.priceEur)} · {d.reply}</p>
        </div>)}
      </details>
    </div>}
    {last?.status === 'Accepted' ? <p>协议不冻结预算，球员转会或进入下个预算年度后失效。</p> : <>
      {last && <>
        <label className="block">报价（欧元） · 最高 {euros(max)}
          <input className="field mt-1" type="number" disabled={busy} value={amount}
            onChange={e => setAmount(e.target.value)} />
        </label>
        {last.priceEur <= available && <button className="secondary" disabled={busy}
          onClick={() => setAmount(String(last.priceEur))}>填入卖方要价</button>}
        {!valid && <p role="alert">请输入预算及要价范围内的正整数。</p>}
      </>}
      <textarea className="field" aria-label="谈判留言" placeholder="给卖方留言（选填）"
        value={reason} maxLength={500} disabled={busy} onChange={e => setReason(e.target.value)} />
      <button className="primary w-full" disabled={busy || blocked || !valid} onClick={submit}>
        {pending ? '等待卖方回复…' : last ? '提交报价' : '向俱乐部询价'}
      </button>
    </>}
  </div>
}
