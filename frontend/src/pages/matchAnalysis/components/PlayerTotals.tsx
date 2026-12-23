import { display, group, type Row } from '../functions/readReport'
import { crossRate, percentage, rate } from '../functions/metrics'

export function PlayerTotals({ stats }: { stats: Row }) {
  const p = group(stats.passing)
  const d = group(stats.defense)
  const s = group(stats.shooting)
  const cards = group(stats.discipline)
  return (
    <>
      <h3 className="font-bold">全场数据</h3>
      <p>
        射正 {display(s.onTarget)} · 禁区内射门 {display(s.insideBox)} · 射门被封堵 {display(s.blocked)}
      </p>
      <p>
        成功传球 {display(p.completed)} · 向前 {display(p.forward)} · 渐进 {display(p.progressive)} · 传入禁区{' '}
        {display(p.boxEntries)} · 传中成功率 {percentage(crossRate(stats))}
      </p>
      <p>
        地面对抗成功率 {percentage(rate(d.won, d.lost))} · 争顶成功率{' '}
        {percentage(rate(d.aerialWon, d.aerialLost))} · 解围 {display(d.clearances)}
      </p>
      <p>
        过人 {display(d.takeOnsWon)} · 被过 {display(d.dribbledPast)} · 抢断 {display(d.tackles)} · 拦截{' '}
        {display(d.interceptions)} · 封堵 {display(s.blocks)}
      </p>
      <p>
        门将接住 {display(s.held)} · 拨出 {display(s.parried)}
      </p>
      <p>
        犯规 {display(cards.foulsCommitted)} · 黄牌 {display(cards.yellowCards)} · 直红{' '}
        {display(cards.straightReds)} · 越位 {display(cards.offsides)}
      </p>
    </>
  )
}
