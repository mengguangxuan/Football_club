import { label, matchClock, seconds } from '../functions/labels'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { useState } from 'react'
import { display, group, numberOf, rows, type Review } from '../functions/readReport'
import { percentage, passRate } from '../functions/metrics'
import { heat } from '../functions/pitch'
import { playerName } from '@/ui/career/players'

export function Players({ review, detail, side }: { review: Review; detail: DetailedMatch; side: number }) {
  const { entries, movement } = review.sides[side]
  const [selected, set] = useState(entries.find((e) => e.stats)?.index)
  const [order, sort] = useState({ column: 0, direction: -1 })
  const labels = ['分钟', '进球', '助攻', '射门', '关键传球', '传球成功率', '触球', '对抗胜', '失权']
  const name = (index: number) => playerName(detail.participants, entries[index].id)
  const lines = entries
    .map(({ id, index, stats }) => {
      const p = group(stats?.passing),
        d = group(stats?.defense)
      const state = detail.playerStates.find((s) => s.athleteId === id)
      const starter = detail.openingPlans.some((t) => t.lineup.starters.some((s) => s.athleteId === id))
      const status =
        (!stats ? '未上场' : starter ? '首发' : '替补') +
        (state && 'Dismissed' in state.status
          ? ' · 罚下'
          : state && 'Withdrawn' in state.status
            ? ' · 下场'
            : '')
      const minutes = numberOf(stats?.playedMs)
      const values = [
        minutes === undefined ? undefined : minutes / 60000,
        stats?.goals,
        p.assists,
        stats?.shots,
        p.keyPasses,
        stats && passRate(stats),
        p.touches,
        d.won,
        stats && rows(movement.turnovers).filter((t) => t.lostBy === index).length,
      ].map(numberOf)
      return { id, index, status, values, stats }
    })
    .sort((a, b) => {
      const x = a.values[order.column],
        y = b.values[order.column]
      return x === undefined ? Number(y !== undefined) : y === undefined ? -1 : (x - y) * order.direction
    })
  const stats = selected === undefined ? undefined : entries[selected].stats
  const spatial = group(stats?.spatial),
    d = group(stats?.defense),
    s = group(stats?.shooting)
  const [half, change] = useState('')
  const halves = (half ? [half] : ['firstHalf', 'secondHalf']).map((h) => group(spatial[h]))
  const bins = heat(halves)
  return (
    <div className="space-y-4">
      <section className="panel overflow-auto p-3">
        <table className="w-full whitespace-nowrap text-right text-sm tabular-nums">
          <thead>
            <tr>
              <th className="sticky left-0 bg-panel text-left">球员</th>
              {labels.map((label, i) => (
                <th className="p-2" key={i}>
                  <button
                    onClick={() => sort({ column: i, direction: order.column === i ? -order.direction : -1 })}
                  >
                    {label}
                    {order.column === i ? (order.direction === 1 ? ' ↑' : ' ↓') : ''}
                  </button>
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {lines.map((l) => (
              <tr key={l.id} className="border-t border-line">
                <td className="sticky left-0 bg-panel py-2 text-left">
                  <button
                    className="aria-pressed:text-accent"
                    aria-pressed={selected === l.index}
                    disabled={!l.stats}
                    onClick={() => set(l.index)}
                  >
                    {name(l.index)} <small>{l.status}</small>
                  </button>
                </td>
                {l.values.map((v, i) => (
                  <td className="px-2" key={i}>
                    {!l.stats ? '—' : i === 5 ? percentage(v) : display(v)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </section>
      {stats && selected !== undefined && (
        <section className="panel grid gap-5 p-5 text-sm lg:grid-cols-2">
          <div className="space-y-3">
            <h3 className="font-bold">{name(selected)} · 位置热区 →</h3>
            <select
              className="field"
              aria-label="热区时段"
              value={half}
              onChange={(e) => change(e.target.value)}
            >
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
                  {(half ? half === 'firstHalf' : i === 0) ? '上' : '下'}半场 · 跑动 {display(r.meters)} m ·
                  冲刺 {display(r.sprints)} 次 · 高速 {seconds(r.highMs)} · 冲刺 {seconds(r.sprintMs)} ·
                  模拟疲劳 {display(h.lastFatigue)}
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
      )}
    </div>
  )
}
