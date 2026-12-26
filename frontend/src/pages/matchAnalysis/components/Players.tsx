import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { useState } from 'react'
import { display, type Review } from '../functions/readReport'
import { percentage } from '../functions/metrics'
import { playerName } from '@/ui/career/players'
import { playerRows } from '@/pages/matchAnalysis/functions/playerRows'
import { PlayerDetail } from '@/pages/matchAnalysis/components/PlayerDetail'

export function Players({ review, detail, side }: { review: Review; detail: DetailedMatch; side: number }) {
  const { entries, movement } = review.sides[side]
  const [selected, set] = useState(entries.find((e) => e.stats)?.index)
  const [order, sort] = useState({ column: 0, direction: -1 })
  const labels = ['分钟', '进球', '助攻', '射门', '关键传球', '传球成功率', '直塞尝试', '直塞成功', '触球', '对抗胜', '失权']
  const name = (index: number) => playerName(detail.participants, entries[index].id)
  const lines = playerRows(review.sides[side], detail, order)
  const stats = selected === undefined ? undefined : entries[selected].stats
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
        <PlayerDetail key={side + "-" + selected} side={side} stats={stats} selected={selected} movement={movement} name={name} />
      )}
    </div>
  )
}
