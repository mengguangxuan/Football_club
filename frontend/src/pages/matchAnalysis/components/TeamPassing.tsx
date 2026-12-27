import { useState } from 'react'
import { label, matchClock } from '../functions/labels'
import { PassMap } from './PassMap'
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
  const [passer, setPasser] = useState<number>()
  const [onlyThrough, setOnlyThrough] = useState(false)
  const passes = rows(movement.passes).filter(pass =>
    (passer === undefined || pass.passer === passer) && (!onlyThrough || pass.throughBall === true))
  const links = rows(movement.network).filter(edge => passer === undefined || edge.passer === passer)
  return (
    <section className="panel space-y-3 p-5 text-sm">
      <div className="flex min-h-10 flex-wrap items-center justify-between gap-2">
        <h3 className="font-bold">传球路线 · {passes.length} 次</h3>
        <div className="flex flex-wrap items-center gap-3">
          <select className="field max-w-36 text-xs" style={{ width: 'auto' }} aria-label="传球球员" value={passer ?? ''}
            onChange={e => setPasser(e.target.value === '' ? undefined : Number(e.target.value))}>
            <option value="">全队</option>
            {review.sides[side].entries.map(({ index, stats }) => stats && (
              <option key={index} value={index}>{name(index)}</option>
            ))}
          </select>
          {movement.throughBallsRecorded === true && (
            <label className="flex items-center gap-2">
              <input type="checkbox" checked={onlyThrough} onChange={e => setOnlyThrough(e.target.checked)} />
              只看直塞
            </label>
          )}
        </div>
      </div>
      <PassMap passes={passes} side={side} />
      <ThroughBalls movement={movement} passer={passer} name={name} />
      {onlyThrough ? (
        <ol className="max-h-60 overflow-auto">
          {passes.map((pass, i) => (
            <li key={i} className="border-b border-line py-1">
              {matchClock(group(pass.start).matchMs)} · {name(pass.passer)} → {name(pass.throughTarget)}
              {' · '}{label(pass.result)}
              {typeof pass.receiver === 'number' && pass.receiver !== pass.throughTarget &&
                ' · 实际接球 ' + name(pass.receiver)}
            </li>
          ))}
        </ol>
      ) : (
        <>
          <h3 className="font-bold">传球网络 · 全场成功次数</h3>
          <ol className="max-h-60 overflow-auto">
            {links.sort((a, b) => Number(b.completed) - Number(a.completed)).map((e, i) => (
              <li className="border-b border-line py-1" key={i}>
                {name(e.passer)} → {name(e.receiver)} <b className="float-right">{display(e.completed)}</b>
              </li>
            ))}
          </ol>
        </>
      )}
      <p>
        全队 · 向前 {display(p.forward)} · 渐进 {display(p.progressive)} · 进入进攻三区{' '}
        {display(p.finalThirdEntries)} · 传中成功 {percentage(crossRate(team))}
      </p>
      {['firstHalf', 'secondHalf'].map((half, i) => {
        const shape = group(group(team.shape)[half])
        return (
          <details key={half}>
            <summary>
              {i ? '下' : '上'}半场 · 宽 {display(shape.widthMeters)} m · 深 {display(shape.depthMeters)} m ·
              防线 {display(shape.lineHeightMeters)} m
            </summary>
            <p className="text-muted">球员平均站位 · 编号对应下方名单</p>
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
