import { GoalMesh } from './GoalMesh'
import { useState } from 'react'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { Review } from '../functions/readReport'
import { matchClock } from '../functions/labels'
import { playerName } from '@/ui/career/players'

const lateral = (x: number) =>
  x === 0 ? '正中' : (x < 0 ? '左 ' : '右 ') + Math.abs(x).toFixed(2) + ' 米'

export function GoalMap({ review, detail }: { review: Review; detail: DetailedMatch }) {
  const [selected, select] = useState(0)
  const [replay, bump] = useState(0)
  const { goals, report } = review
  const goal = goals[selected] ?? goals[0]
  if (!goal) return null
  const name = (id: string) => playerName(detail.participants, id)
  const labels = goals.map(({ ms, side }) => {
    const fact = detail.events.find((e) => e.clock.matchTimeMs === ms && 'Goal' in e.fact &&
      e.fact.Goal.teamId === report.teamIds[side])?.fact
    const credit = fact && 'Goal' in fact && fact.Goal.credit
    return credit ? ('ScoredBy' in credit ? name(credit.ScoredBy.athleteId) :
      name(credit.OwnGoalBy.athleteId) + '（乌龙）') : side ? '客队' : '主队'
  })
  return (
    <section className="panel space-y-4 p-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3>进球落点</h3>
        <span className="text-xs text-muted">进攻方正对球门 · 宽 7.4 米，高 2.5 米</span>
      </div>
      <div className="grid items-center gap-5 lg:grid-cols-[3fr_2fr]">
        <div>
          <svg viewBox="0 0 820 336" className="w-full" role="img" aria-label="球门正视图，编号对应进球顺序，蓝色三角为所选进球过线时门将的横向位置">
            <rect x="40" y="34" width="740" height="250" fill="#183c39" />
            <GoalMesh key={replay} x={410 + 100 * goal.offset} y={284 - 100 * goal.height} />
            <path d="M287 34V284 M533 34V284 M40 117H780 M40 201H780" stroke="#65908a" strokeDasharray="6 7" />
            <path d="M40 284V34H780V284" fill="none" stroke="#e7f2ef" strokeWidth="7"/>
            <path d="M18 284H802" stroke="#e7f2ef" strokeWidth="2"/>
            {goal.keeperOffset !== undefined && Math.abs(goal.keeperOffset) <= 3.7 &&
              <path transform={`translate(${410 + 100 * goal.keeperOffset} 289)`} d="M0 0L-14 24H14Z" fill="#7dd3fc"/>}
            {[...goals.filter((g) => g !== goal), goal].map((g) => (
              <g key={g.ms} transform={`translate(${410 + 100 * g.offset} ${284 - 100 * g.height})`}>
                <circle r="19" fill={g === goal ? '#d6fb8a' : '#dde7ee'} stroke="#13282c" strokeWidth="3"/>
                <text textAnchor="middle" y="7" fontSize="21" fontWeight="bold" fill="#13282c">{goals.indexOf(g) + 1}</text>
              </g>
            ))}
          </svg>
          <div className="text-sm leading-6 tabular-nums" aria-live="polite">
            <p className="text-accent">{matchClock(goal.ms)} · {labels[goals.indexOf(goal)]} · {lateral(goal.offset)}，高 {goal.height.toFixed(2)} 米</p>
            {goal.keeper && goal.keeperOffset !== undefined && goal.depth !== undefined &&
              <p><span className="text-sky-300">▲</span> 过线时 {name(goal.keeper)} 在{lateral(goal.keeperOffset)}，距门线 {goal.depth.toFixed(2)} 米</p>}
            {goal.gap !== undefined && goal.nearHeight !== undefined &&
              <p>球与门将最近时，水平距离 {goal.gap.toFixed(2)} 米，球高 {goal.nearHeight.toFixed(2)} 米</p>}
          </div>
        </div>
        <div className="max-h-80 space-y-1 overflow-auto">
          {goals.map((g, i) => (
            <button key={g.ms} type="button" aria-pressed={g === goal} onClick={() => { select(i); bump(n => n + 1) }}
              className="flex w-full items-center gap-3 rounded-lg px-3 py-2 text-left text-sm hover:bg-white/5 aria-pressed:bg-accent/10 aria-pressed:text-accent">
              <b>{i + 1}</b><span className="tabular-nums">{matchClock(g.ms)}</span>
              <span className="flex-1">{labels[i]}</span><span>{g.side ? '客' : '主'}</span>
            </button>
          ))}
        </div>
      </div>
      <p className="text-xs text-muted">点选进球可重播触网示意。落点为球心通过判定面的位置。水平距离按门将位置计算，未计入手臂伸展和扑救姿态。</p>
    </section>
  )
}
