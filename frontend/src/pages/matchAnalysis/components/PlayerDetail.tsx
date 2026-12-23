import { label, matchClock, seconds } from '../functions/labels'
import { useState } from 'react'
import { display, group, rows } from '../functions/readReport'
import { percentage } from '../functions/metrics'
import { heat } from '../functions/pitch'
import { type Row } from '@/pages/matchAnalysis/functions/readReport'

export function PlayerDetail({
  stats,
  movement,
  selected,
  name,
}: {
  stats: Row
  movement: Row
  selected: number
  name: (index: number) => string
}) {
  const spatial = group(stats?.spatial),
    d = group(stats?.defense),
    s = group(stats?.shooting)
  const [half, change] = useState('')
  const halves = (half ? [half] : ['firstHalf', 'secondHalf']).map((h) => group(spatial[h]))
  const bins = heat(halves)
  return (
    <section className="panel grid gap-5 p-5 text-sm lg:grid-cols-2">
      <div className="space-y-3">
        <h3 className="font-bold">{name(selected)} · 位置热区 →</h3>
        <select className="field" aria-label="热区时段" value={half} onChange={(e) => change(e.target.value)}>
          <option value="">全场</option>
          <option value="firstHalf">上半场</option>
          <option value="secondHalf">下半场</option>
        </select>
        {bins.length ? (
          <div className="pitch-turf grid aspect-[5/3] grid-cols-10">
            {bins.map((v, i) => (
              <span
                key={i}
                className="grid place-items-center text-[8px] sm:text-[10px]"
                style={{ backgroundColor: 'rgba(246,154,72,' + v / Math.max(...bins, 0.001) + ')' }}
              >
                {v ? percentage(v * 100) : ''}
              </span>
            ))}
          </div>
        ) : (
          <p>暂无位置样本</p>
        )}
        {halves.map((h, i) => {
          const r = group(h.running)
          return (
            <p key={i}>
              {(half ? half === 'firstHalf' : i === 0) ? '上' : '下'}半场 · 跑动 {display(r.meters)} m · 冲刺{' '}
              {display(r.sprints)} 次 · 高速 {seconds(r.highMs)} · 冲刺 {seconds(r.sprintMs)} · 模拟疲劳{' '}
              {display(h.lastFatigue)}
            </p>
          )
        })}
      </div>
      <div className="space-y-3">
        <h3 className="font-bold">全场数据</h3>
        <p>
          过人 {display(d.takeOnsWon)} · 被过 {display(d.dribbledPast)} · 抢断 {display(d.tackles)} · 拦截{' '}
          {display(d.interceptions)} · 封堵 {display(s.blocks)}
        </p>
        <p>
          门将接住 {display(s.held)} · 拨出 {display(s.parried)}
        </p>
        <p>传球去向 · 附近有对手不代表受到压迫</p>
        <ol className="max-h-64 overflow-auto">
          {rows(movement.passes)
            .filter((a) => a.passer === selected)
            .map((a, i) => (
              <li key={i} className="border-t border-line py-1">
                {matchClock(group(a.start).matchMs)} ·{' '}
                {a.result === 'Completed' ? '✓' : a.result === 'Unresolved' ? '?' : '×'} {label(a.result)}{' '}
                {typeof a.receiver === 'number' ? name(a.receiver) : ''}{' '}
                {a.nearbyOpponent ? '附近有对手' : ''}
              </li>
            ))}
        </ol>
      </div>
    </section>
  )
}
