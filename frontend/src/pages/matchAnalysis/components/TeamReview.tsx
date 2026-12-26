import { ReportPitch } from './ReportPitch'
import { label, matchClock } from '../functions/labels'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { display, group, rows, type Review } from '../functions/readReport'
import { percentage, rate } from '../functions/metrics'
import { playerName } from '@/ui/career/players'
import { TeamPassing } from '@/pages/matchAnalysis/components/TeamPassing'
import { Turnovers } from '@/pages/matchAnalysis/components/Turnovers'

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
  const d = group(team.defense),
    s = group(team.shooting)
  const shots = rows(movement.shotAttempts)
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <section className="panel space-y-3 p-5 text-sm">
        <h3 className="font-bold">射门 · 向右进攻 →</h3>
        <ReportPitch side={side} points={shots.map((a) => a.start)} goals={shots.map(a => a.result === 'Goal')} />
        <p className="text-xs text-muted"><span className="text-accent">● 进球</span>　<span className="text-rose-action">● 其他射门</span></p>
        <ol className="max-h-44 overflow-auto">
          {shots.map((a, i) => (
            <li key={i} className={a.result === 'Goal' ? 'bg-accent-soft font-bold text-accent' : ''}>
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
      <TeamPassing review={review} side={side} name={name} />
      <Turnovers movement={movement} opp={opp} side={side} name={name} shotsOnly={shotsOnly} />
    </div>
  )
}
