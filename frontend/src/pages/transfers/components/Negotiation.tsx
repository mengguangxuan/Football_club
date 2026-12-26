import { advice, offerNote } from '../functions/advice'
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
  salePercent: number
  blocked: boolean
}

const labels = { Asking: '卖方要价', Counter: '卖方还价', Rejected: '报价被拒 · 维持要价', Accepted: '已接受报价，待签入' }

export function Negotiation({ player, history, available, reference, salePercent, blocked }: Props) {
  const { team, run, busy } = useCareer()
  const last = history[0]
  const seller = player.club.name
  const max = Math.min(available, last?.priceEur ?? reference)
  const guide = advice(last, available, reference, salePercent)
  const [amount, setAmount] = useState(guide.bid === null ? '' : String(guide.bid))
  const [reason, setReason] = useState('')
  const [pending, setPending] = useState(false)
  const offerEur = last ? Number(amount) : null
  const valid = offerEur === null || (Number.isSafeInteger(offerEur) && offerEur > 0 && offerEur <= max)
  async function submit() {
    setPending(true)
    const ok = await run(send => send(write => new NegotiateTransferApi({
      write, teamId: team, seller: player.club.id, athleteId: player.id, offerEur, reason,
    })), player.club.name + ' 已回复。')
    if (!ok) window.scrollTo(0, 0)
    setPending(false)
  }
  return <div className="mb-4 space-y-3 text-sm">
    {last && <div className="space-y-2 rounded-xl bg-inset p-3">
      <strong className="text-accent">{seller} · {labels[last.status]} {euros(last.priceEur)}</strong>
      {!last.reply.includes('系统') && <p className="break-words">{last.reply}</p>}
      {last.offerEur !== null && <p>上次报价 {euros(last.offerEur)}
        {last.status !== 'Accepted' && ' · 相差 ' + euros(last.priceEur - last.offerEur)}</p>}
      <details>
        <summary className="cursor-pointer text-muted">谈判记录（{history.length}）</summary>
        {history.map(d => <div key={d.revision} className="mt-2 break-words border-t border-line pt-2">
          <p>我方 · {d.offerEur ? euros(d.offerEur) : '询价'} {d.reason}</p>
          <p>{seller} · {labels[d.status]} {euros(d.priceEur)}</p>
          <p className="text-muted">{d.reply}</p>
        </div>)}
      </details>
    </div>}
    {last?.status === 'Accepted' ? <p>尚未签入。请点「办理签入」核对金额并确认，球员才会加入一线队。协议不冻结预算，球员转会或进入下个预算年度后失效。</p> : <>
      <div className="space-y-1 rounded-xl border border-line p-3">
        <strong>谈判助手 · {last ? '第 ' + history.length + ' 轮报价' : '了解卖方意向'}</strong>
        <p>{guide.tip}</p>
        {guide.target && <p className="font-semibold text-accent">建议报价 {euros(guide.target)}</p>}
        {guide.short && <p className="text-muted">{guide.short}也可以先暂停谈判。</p>}
        {guide.bid !== null && guide.bid !== last?.priceEur && <button className="secondary" disabled={busy}
          onClick={() => setAmount(String(guide.bid))}>填入建议价</button>}
      </div>
      {last && <>
        <label className="block">报价（欧元） · 最高 {euros(max)}
          <input className="field mt-1" type="number" placeholder="输入报价" disabled={busy} value={amount}
            onChange={e => setAmount(e.target.value)} />
        </label>
        {last.priceEur <= available && <button className="secondary" disabled={busy}
          onClick={() => setAmount(String(last.priceEur))}>填入卖方要价</button>}
        {valid && offerEur !== null && <p className="text-muted" aria-live="polite">
          {offerNote(last, offerEur, available)} 若成交，剩余 {euros(available - offerEur)}。
        </p>}
        {amount && !valid && <p role="alert">请输入预算及要价范围内的正整数。</p>}
      </>}
      <button className="secondary" disabled={busy || !!reason.trim()}
        onClick={() => setReason(last && offerEur === last.priceEur ? '我们愿意按贵方要价成交，请确认。'
          : last?.offerEur && (offerEur ?? 0) <= last.offerEur ? '目前我们的预算有限，贵方能否再考虑一下这份报价？'
          : guide.draft)}>帮我起草留言</button>
      <textarea className="field" aria-label="谈判留言" placeholder="给卖方留言（选填）"
        value={reason} maxLength={500} disabled={busy} onChange={e => setReason(e.target.value)} />
      <p className="text-xs text-muted">每轮谈判耗时 20 分钟。留言可修改或留空。提交后才会发给卖方。</p>
      <button className="primary w-full" disabled={busy || blocked || !valid} onClick={submit}>
        {pending ? '等待卖方回复…' : last ? '提交报价' : '向俱乐部询价'}
      </button>
    </>}
  </div>
}
