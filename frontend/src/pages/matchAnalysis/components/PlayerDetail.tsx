import { ThroughBalls } from './ThroughBalls'
import { PassMap } from './PassMap'
import { PlayerTotals } from './PlayerTotals'
import { label, matchClock, seconds } from '../functions/labels'
import { useState } from 'react'
import { display, group, rows } from '../functions/readReport'
import { percentage } from '../functions/metrics'
import { heat } from '../functions/pitch'
import { type Row } from '@/pages/matchAnalysis/functions/readReport'

export function PlayerDetail({
  stats,
  movement,
  side,
  selected,
  name,
}: {
  stats: Row
  movement: Row
  side: number
  selected: number
  name: (index: number) => string
}) {
  const [onlyThrough, filter] = useState(false)
  const passes = rows(movement.passes).filter(a => a.passer === selected && (!onlyThrough || a.throughBall))
  const spatial = group(stats.spatial)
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
              {display(h.lastFatigue)} · 带球 {display(h.carryMeters)} m · 渐进带球{' '}
              {display(h.progressiveCarries)} 次
            </p>
          )
        })}
      </div>
      <div className="space-y-3">
        <PlayerTotals stats={stats} />
        <ThroughBalls movement={movement} passer={selected} name={name} />
        <div className="flex items-center justify-between">
          <h3 className="font-bold">传球去向 · {passes.length} 次</h3>
          {movement.throughBallsRecorded === true && (
            <label className="flex items-center gap-2">
              <input type="checkbox" checked={onlyThrough} onChange={e => filter(e.target.checked)} />
              只看直塞
            </label>
          )}
        </div>
        {passes.length > 0 ? <PassMap passes={passes} side={side} /> :
          <p className="text-muted">{onlyThrough ? '本场没有直塞尝试' : '没有传球记录'}</p>}
        <p className="text-xs text-muted">附近有对手不代表受到压迫</p>
        <ol className="max-h-64 overflow-auto">
          {passes
            .map((a, i) => (
              <li key={i} className="border-t border-line py-1">
                {matchClock(group(a.start).matchMs)} ·{' '}
                {a.throughBall === true && typeof a.throughTarget === 'number' && (
                  <strong className="text-[#ffcd54]">直塞 → {name(a.throughTarget)} </strong>
                )}
                {a.result === 'Completed' ? '✓' : a.result === 'Unresolved' ? '?' : '×'} {label(a.result)}{' '}
                {typeof a.receiver === 'number' && a.receiver !== a.throughTarget ? '接球 ' + name(a.receiver) : ''}{' '}
                {a.assist ? '助攻' : a.keyPass ? '创造射门' : ''}{' '}
                {a.nearbyOpponent ? '附近有对手' : ''}
              </li>
            ))}
        </ol>
      </div>
    </section>
  )
}
