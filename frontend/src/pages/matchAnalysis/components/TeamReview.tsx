import { label, matchClock, causes } from '../functions/labels'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { useState } from 'react'
import { display, group, rows, type Review, type Row } from '../functions/readReport'
import { percentage, rate, crossRate } from '../functions/metrics'
import { project, zone } from '../functions/pitch'
import { Pitch } from '@/ui/pitch/Pitch'
import { playerName } from '@/ui/career/players'

export function TeamReview({
  review,
  side,
  detail,
  shotsOnly,
}: {
  review: Review
  side: number
  detail: DetailedMatch
  shotsOnly: boolean
}) {
  const { team, movement } = review.sides[side]
  const opp = review.sides[1 - side].movement
  const name = (index: unknown, s = side) =>
    playerName(detail.participants, review.report.squads[s][Number(index)])
  const p = group(team.passing),
    d = group(team.defense),
    s = group(team.shooting)
  const [cause, setCause] = useState(''),
    [area, setArea] = useState(''),
    [result, setResult] = useState(shotsOnly ? 'shotsAgainst' : '')
  const [selected, select] = useState<Row>()
  const losses = rows(movement.turnovers).filter(
    (t) =>
      (!cause || t.cause === cause) &&
      (!area || zone(group(t.loss), side) === area) &&
      (!result || !!t[result]),
  )
  const loss = selected && losses.includes(selected) ? selected : losses[0]
  const shots = rows(movement.shotAttempts)
  const linked = loss ? rows(opp.shotAttempts).filter((a) => a.phaseIndex === loss.opponentPhase) : []
  function map(points: unknown[]) {
    return (
      <Pitch
        labels={false}
        markers={points.flatMap((point, i) => {
          const pos = project(group(point), side)
          return pos
            ? [
                {
                  point: pos,
                  id: String(i),
                  number: i + 1,
                  label: String(i + 1),
                  side: i === 0 ? ('home' as const) : ('away' as const),
                },
              ]
            : []
        })}
      />
    )
  }
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <section className="panel space-y-3 p-5 text-sm">
        <h3 className="font-bold">射门 · 向右进攻 →</h3>
        {map(shots.map((a) => a.start))}
        <ol className="max-h-44 overflow-auto">
          {shots.map((a, i) => (
            <li key={i}>
              {i + 1} · {matchClock(group(a.start).matchMs)} · {name(a.shooter)} · {label(a.result)}{' '}
              {a.woodwork ? '中框' : ''}
            </li>
          ))}
        </ol>
        <p>
          禁区内 {display(s.insideBox)} · 被封堵 {display(s.blocked)} · 未判定 {display(s.unresolved)}
        </p>
        <p>
          抢断 {display(d.tackles)} · 拦截 {display(d.interceptions)} · 解围 {display(d.clearances)} · 封堵{' '}
          {display(s.blocks)}
        </p>
        <p>
          地面对抗成功 {percentage(rate(d.won, d.lost))} · 高球争抢成功{' '}
          {percentage(rate(d.aerialWon, d.aerialLost))}
        </p>
      </section>
      <section className="panel space-y-3 p-5 text-sm">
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
                {i ? '下' : '上'}半场 · 宽 {display(shape.widthMeters)} m · 深 {display(shape.depthMeters)} m
                · 防线 {display(shape.lineHeightMeters)} m
              </summary>
              {map(
                review.sides[side].entries.map(({ stats }) => {
                  const pos = group(group(stats?.spatial)[half])
                  return { xMeters: pos.meanXMeters, yMeters: pos.meanYMeters }
                }),
              )}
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
      <section className="panel space-y-4 p-5 lg:col-span-2">
        <h3>失权后续 · 全场反击 {display(movement.counterAttacks)} 次</h3>
        <div className="grid gap-2 sm:grid-cols-3">
          <select
            aria-label="失权原因"
            className="field"
            value={cause}
            onChange={(e) => setCause(e.target.value)}
          >
            <option value="">全部原因</option>
            {Object.keys(causes).map((x) => (
              <option key={x} value={x}>
                {label(x)}
              </option>
            ))}
          </select>
          <select
            aria-label="失权区域"
            className="field"
            value={area}
            onChange={(e) => setArea(e.target.value)}
          >
            <option value="">全部区域</option>
            {['前场', '中场', '后场'].map((x) => (
              <option key={x}>{x}</option>
            ))}
          </select>
          <select
            aria-label="后续结果"
            className="field"
            value={result}
            onChange={(e) => setResult(e.target.value)}
          >
            <option value="">全部后果</option>
            <option value="shotsAgainst">对手射门</option>
            <option value="counterAttack">反击</option>
            <option value="goalAgainst">失球</option>
          </select>
        </div>
        {loss ? (
          <div className="grid gap-4 text-sm sm:grid-cols-2">
            <div className="max-h-80 overflow-auto">
              {losses.map((t, i) => (
                <button
                  className="block w-full border-b border-line py-2 text-left aria-pressed:text-accent"
                  key={i}
                  aria-pressed={t === loss}
                  onClick={() => select(t)}
                >
                  {matchClock(group(t.loss).matchMs)} · {name(t.lostBy)} · {label(t.cause)} ·{' '}
                  {display(t.shotsAgainst)} 脚 {t.counterAttack ? '反击' : ''} {t.goalAgainst ? '失球' : ''}
                </button>
              ))}
            </div>
            <div>
              {map([loss.loss, loss.recovery, ...linked.map((a) => a.start)])}1 失权 {name(loss.lostBy)} · 2
              夺回 {name(loss.recoveredBy, 1 - side)}{' '}
              {linked.map((a, i) => (
                <span key={i}>
                  {' '}
                  · {i + 3} 射门 {name(a.shooter, 1 - side)}
                </span>
              ))}
            </div>
          </div>
        ) : (
          <p>没有符合条件的失权记录。</p>
        )}
      </section>
    </div>
  )
}
