import { useState } from 'react'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { Pitch } from '@/ui/pitch/Pitch'
import { GoalNet } from '@/ui/pitch/GoalNet'
import { label, matchClock } from '../functions/labels'
import type { Review } from '../functions/readReport'
import { shotRoutes } from '../functions/shotRoutes'
import { PitchArrow } from './PitchArrow'

export function ShotMap({ review, detail, side, name }: {
  review: Review
  detail: DetailedMatch
  side: number
  name: (index: unknown) => string
}) {
  const [selected, select] = useState<number>()
  const shots = shotRoutes(review, detail, side)
  const shown = shots.filter(s => selected === undefined || s.index === selected)
  // Zoom both the markings and the overlay together, keeping every shot in view.
  const zoom = shots.every(({ start }) => !start ||
    (start.x >= 62 && start.y >= 27 && start.y <= 73)) ? 2.25 : 1
  return (
    <>
      <div className="flex min-h-10 flex-wrap items-center justify-between gap-2">
        <h3 className="font-bold">射门位置 · {shots.length} 次</h3>
        <button className="secondary text-xs" disabled={selected === undefined} onClick={() => select(undefined)}>
          显示全部
        </button>
      </div>
      <div className="overflow-hidden rounded-xl">
        <div style={{ transform: `scale(${zoom})`, transformOrigin: '97% 50%' }}>
          <Pitch labels={false} markers={[]} overlay={
            <>
              <GoalNet side="right" />
              <svg className="absolute inset-0 size-full overflow-visible" viewBox="0 0 110 72"
                preserveAspectRatio="none" role="img" aria-label="射门起点与进球过线点">
                {shown.map(({ start, end, scored, index }) => {
                  if (!start) return null
                  // A short dashed cue indicates the goal direction only, never an invented outcome.
                  const scale = Math.min(.65, 10 / Math.hypot(100 - start.x, 50 - start.y))
                  const towardGoal = { x: start.x + (100 - start.x) * scale, y: start.y + (50 - start.y) * scale }
                  return (
                    <g key={index} color={scored ? '#d1f98c' : '#ffad98'}>
                      <PitchArrow start={start} end={end ?? towardGoal} dashed={!end} width={(end ? .9 : .6) / zoom} size={1 / zoom} />
                    </g>
                  )
                })}
                {shown.map(({ start, index, scored }) => start && (
                  <g key={index} transform={`translate(${start.x * 1.1} ${start.y * .72}) scale(${1 / zoom})`}>
                    <ellipse rx="2.3" ry="2.85" fill={scored ? '#d1f98c' : '#f39489'} stroke="#102823" strokeWidth=".25" />
                    <text y="1.05" fill="#0b1017" fontWeight="bold" fontSize="3.25" textAnchor="middle">{index + 1}</text>
                  </g>
                ))}
              </svg>
            </>
          } />
        </div>
      </div>
      <p className="text-xs leading-5 text-muted">
        {zoom > 1 ? '禁区局部' : '全场'} · 向右进攻 →　<span className="text-accent">● 进球</span>　<span className="text-rose-action">● 其他射门</span>
        <br />实线连接进球过线点，短虚线仅指向球门。点击下方记录可单独查看。
      </p>
      {!shots.length && <p className="text-muted">本场没有射门记录</p>}
      <ol className="max-h-52 overflow-auto">
        {shots.map(({ shot, index, ms, scored }) => (
          <li key={index}>
            <button type="button" aria-pressed={selected === index}
              className="flex w-full items-center gap-2 rounded px-2 py-1.5 text-left hover:bg-inset aria-pressed:bg-accent-soft"
              onClick={() => select(selected === index ? undefined : index)}>
              <span className={`grid size-5 shrink-0 place-items-center rounded-full text-xs font-bold text-ink ${scored ? 'bg-accent' : 'bg-rose-action'}`}>
                {index + 1}
              </span>
              <span className="tabular-nums text-muted">{matchClock(ms)}</span>
              <span className="flex-1">{name(shot.shooter)}</span>
              <span className={scored ? 'font-bold text-accent' : ''}>{label(shot.result)} {shot.woodwork ? '中框' : ''}</span>
            </button>
          </li>
        ))}
      </ol>
    </>
  )
}
