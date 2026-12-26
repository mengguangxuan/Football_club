import { ThroughBalls } from './ThroughBalls'
import { ReportPitch } from './ReportPitch'
import { display, group, rows, type Review } from '../functions/readReport'
import { percentage, crossRate } from '../functions/metrics'

export function TeamPassing({
  review,
  side,
  name,
}: {
  review: Review
  side: number
  name: (index: unknown) => string
}) {
  const { team, movement } = review.sides[side]
  const p = group(team.passing)
  return (
    <section className="panel space-y-3 p-5 text-sm">
      <ThroughBalls movement={movement} name={name} />
      <h3 className="font-bold">传球网络 · 成功次数</h3>
      <p>
        向前 {display(p.forward)} · 渐进 {display(p.progressive)} · 进入进攻三区{' '}
        {display(p.finalThirdEntries)} · 传中成功 {percentage(crossRate(team))}
      </p>
      <ol className="max-h-60 overflow-auto">
        {rows(movement.network)
          .sort((a, b) => Number(b.completed) - Number(a.completed))
          .map((e, i) => (
            <li className="border-b border-line py-1" key={i}>
              {name(e.passer)} → {name(e.receiver)} <b className="float-right">{display(e.completed)}</b>
            </li>
          ))}
      </ol>
      {['firstHalf', 'secondHalf'].map((half, i) => {
        const shape = group(group(team.shape)[half])
        return (
          <details key={half}>
            <summary>
              {i ? '下' : '上'}半场 · 宽 {display(shape.widthMeters)} m · 深 {display(shape.depthMeters)} m ·
              防线 {display(shape.lineHeightMeters)} m
            </summary>
            <ReportPitch
              side={side}
              points={review.sides[side].entries.map(({ stats }) => {
                const pos = group(group(stats?.spatial)[half])
                return { xMeters: pos.meanXMeters, yMeters: pos.meanYMeters }
              })}
            />
            {review.sides[side].entries.map(
              ({ id, index, stats }) =>
                stats && (
                  <span key={id}>
                    {index + 1} {name(index)}　
                  </span>
                ),
            )}
          </details>
        )
      })}
    </section>
  )
}
