import { useState } from 'react'
import { useCareer } from '@/layouts/career'
import type { ClubFinances } from '@/objects/finance/apiTypes/ClubFinances'
import { RequestBudgetApi } from '@/apis/finance/RequestBudgetApi'
import { euros } from '../functions/budget'

export function Board({ finance, playing }: { finance: ClubFinances; playing: boolean }) {
  const { team, run, busy } = useCareer()
  const [amount, setAmount] = useState('10000000')
  const [reason, setReason] = useState('')
  const [pending, setPending] = useState(false)
  const b = finance.budgets.find(row => row.teamId === team)
  const d = finance.decisions.flatMap(x => 'Budget' in x && x.Budget.teamId === team ? [x.Budget] : [])[0]
  if (!b) return null
  const amountEur = Number(amount)
  if (d) {
    const waiting = d.conditional && !b.extraEur
    const sold = finance.payments.filter(p => p.seller === team && p.revision > d.revision)
      .reduce((sum, p) => sum + p.feeEur, 0)
    return <div className="mt-4 space-y-2 rounded-xl bg-inset p-4 text-sm">
      <p className="font-bold">董事会回信 · {d.ai ? 'AI' : '本地规则'} · 申请 {euros(d.requestedEur)}</p>
      <p className="text-muted break-words">你的申请 · {d.reason}</p>
      <p className="break-words">{d.reply}</p>
      <p className="text-accent">{waiting ? '附条件批准，需再出售 ' + euros(d.grantedEur - sold) + ' 的球员后到账'
        : !d.grantedEur ? '本次申请未获批准' : (d.grantedEur < d.requestedEur ? '部分批准' : '全额批准') + ' · 已到账 ' + euros(b.extraEur)}</p>
    </div>
  }
  const valid = Number.isSafeInteger(amountEur) && amountEur >= 10000 && amountEur <= 100000000 && !!reason.trim()
  return <details className="mt-4 rounded-xl bg-inset px-4 py-3 text-sm">
    <summary className="cursor-pointer font-bold text-accent">向董事会申请追加预算</summary>
    <p className="my-3 text-muted">每个预算年度只能申请一次，拒绝也计入。可申请 €10,000 至 €100,000,000。</p>
    <label>申请金额（欧元）
      <input className="field mt-1" type="number" value={amount} disabled={busy}
        onChange={e => setAmount(e.target.value)} />
    </label>
    <textarea className="field mt-3" aria-label="申请理由" placeholder="球队遇到了什么困难？你打算如何使用这笔资金？"
      value={reason} disabled={busy} maxLength={500} onChange={e => setReason(e.target.value)} />
    <button className="primary mt-2" disabled={busy || playing || !valid} onClick={async () => {
      setPending(true)
      await run(send => send(write => new RequestBudgetApi({ write, teamId: team, amountEur, reason })),
        '董事会已回复，请查看转会中心的回信。')
      setPending(false)
    }}>{pending ? '董事会审议中…' : '提交预算申请'}</button>
  </details>
}
