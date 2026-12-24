import { Board } from './Board'
import type { ClubFinances } from '@/objects/finance/apiTypes/ClubFinances'
import type { Team } from '@/objects/squad/team/Team'
import { playerName } from '@/ui/career/players'
import { teamName } from '@/ui/career/matches'
import { dateTime } from '@/ui/career/date'
import { euros } from '../functions/budget'
import type { Player } from '../functions/market'

interface Props {
  playing: boolean
  finance: ClubFinances
  team: string
  clubs: Team[]
  players: Player[]
}

export function Budget({ playing, finance, team, clubs, players }: Props) {
  const b = finance.budgets.find(row => row.teamId === team)
  if (!b) return <p role="alert">未找到本队预算。</p>
  const a = b.accounts
  const ledger = finance.payments.filter(p => p.buyer === team || p.seller === team)
  const year = finance.seasonStartYear
  const pounds = (v: number | null) => v === null ? '暂无数据' : '£' + v.toLocaleString('zh-CN')
  return <section className="panel mb-5 px-5 py-4">
    <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
      <div className="col-span-2 sm:col-span-1">
        <p className="eyebrow">{year}/{String(year + 1).slice(-2)} · 可用转会预算</p>
        <strong className="text-2xl tabular-nums text-accent">{euros(b.availableEur)}</strong>
      </div>
      {[
        ['董事会拨款', b.availableEur + b.spentEur - b.returnedEur],
        ['签入支出', b.spentEur],
        ['转出返还 · ' + finance.salePercent + '%', b.returnedEur],
      ].map(([label, amount]) => <div key={label}>
        <p className="eyebrow">{label}</p>
        <p className="mt-1 font-bold tabular-nums">{euros(Number(amount))}</p>
      </div>)}
    </div>
    <Board finance={finance} playing={playing} />
    <p className="mt-2 text-xs text-muted">启用 AI 时，申请、谈判留言及相关球队资料会发送给 Codex。请勿填写私人信息。超时将采用本地规则。</p>
    <details className="mt-3 border-t border-line pt-3 text-sm">
      <summary className="cursor-pointer text-accent">董事会预算说明与转会流水（{ledger.length}）</summary>
      <div className="mt-4 grid gap-5 md:grid-cols-2">
        <div className="space-y-2">
          <h3 className="font-bold">董事会拨款 · 游戏内模拟</h3>
          <p>年度额度 {euros(b.annualEur)}</p>
          {year === 2026 && <p>扣除夏窗净支出 {euros(b.summerNetEur)}（负数为净收入）</p>}
          {b.supportEur > 0 && <p>冬窗保底补足 {euros(b.supportEur)}</p>}
          {b.extraEur > 0 && <p>申请追加到账 {euros(b.extraEur)}</p>}
          {b.emergencyEur > 0 && <p className="text-accent">保级紧急追加 {euros(b.emergencyEur)}</p>}
          <p className="text-xs leading-5 text-muted">每年 7 月重置。买入全额扣款，卖出后董事会保留 {100 - finance.salePercent}%。</p>
        </div>
        {a && <div className="space-y-2">
          <h3 className="font-bold">公开财务参考 · {a.year} 财年</h3>
          <p>营收 {pounds(a.revenueGbp)} · 员工成本 {pounds(a.wagesGbp)}</p>
          <p>税前损益 {pounds(a.preTaxGbp)}</p>
          <p>2026 夏窗买入 {pounds(a.boughtGbp)} · 卖出 {pounds(a.soldGbp)}</p>
          <p className="text-xs leading-5 text-muted">游戏固定汇率 £1 = €1.15。计入营收至少 £1.55 亿，年度额度按 22% 核定，员工成本超过计入营收的 80% 时改为 18%。夏窗后至少保留年度额度的四分之一。</p>
        </div>}
      </div>
      <h3 className="mt-4 border-t border-line py-3 font-bold">本赛季转会流水</h3>
      {!ledger.length && <p className="text-muted">暂无已结算的转会。</p>}
      {ledger.map(p => <div key={p.revision} className="flex flex-wrap justify-between gap-2 py-1.5">
        <span>{dateTime(p.instant)} · {playerName(players, p.athleteId)} · {teamName(clubs, p.seller)} → {teamName(clubs, p.buyer)}</span>
        <span className="tabular-nums">{p.buyer === team ? '支出 ' + euros(p.feeEur)
          : '成交 ' + euros(p.feeEur) + ' · 返还 ' + euros(p.creditedEur)}</span>
      </div>)}
    </details>
  </section>
}
