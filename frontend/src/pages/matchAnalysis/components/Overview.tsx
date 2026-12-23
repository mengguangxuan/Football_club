import { seconds } from '../functions/labels'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { Team } from '@/objects/squad/team/Team'
import { group, display, type Review } from '../functions/readReport'
import { rate, percentage, passRate, consequences } from '../functions/metrics'
import { Timeline } from '@/ui/career/Timeline'

export function Overview({
  review,
  detail,
  teams,
  link,
}: {
  review: Review
  detail: DetailedMatch
  teams: Team[]
  link: (side: number) => string
}) {
  const { sides, report } = review
  const labels = [
    '射门 / 射正',
    '控球',
    '传球成功率',
    '未决传球',
    '角球',
    '犯规',
    '黄牌 / 罚下',
    '直红',
    '越位',
    '乌龙获益 / 无法归属',
  ]
  const values = sides.map(({ team: t }, i) => {
    const d = group(t.discipline)
    const passing = group(t.passing)
    const samples =
      typeof passing.completed === 'number' && typeof passing.failed === 'number'
        ? ' (' + passing.completed + '/' + (passing.completed + passing.failed) + ')'
        : ''
    return [
      display(t.shots) + ' / ' + display(group(t.shooting).onTarget),
      percentage(rate(t.controlledMs, sides[1 - i].team.controlledMs)),
      percentage(passRate(t)) + samples,
      display(group(t.passing).unresolved),
      display(t.cornersAwarded),
      display(d.foulsCommitted),
      display(d.yellowCards) + ' / ' + display(d.dismissals),
      display(d.straightReds),
      display(d.offsides),
      display(t.ownGoalsFor) + ' / ' + display(t.uncreditedGoals),
    ]
  })
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <section className="panel p-5">
        {labels.map((label, i) => (
          <div
            key={label}
            className="grid grid-cols-[1fr_auto_1fr] border-b border-line py-2 text-sm tabular-nums"
          >
            <span className="text-accent">{values[0][i]}</span>
            {label}
            <span className="text-right text-rose-action">{values[1][i]}</span>
          </div>
        ))}
        <p className="my-3 text-xs text-muted">
          活球 {seconds(report.statistics.openPlayMs)} · 争夺 {seconds(report.statistics.contestedMs)}，
          控球率仅含双方控制时间。
        </p>
        {sides.map(({ movement }, i) => {
          const { count, shots } = consequences(movement)
          return (
            count > 0 && (
              <a key={i} className="block py-2 text-sm text-accent" href={link(i)}>
                {i ? '客' : '主'}队 {count} 次失权后对手射门，共 {shots} 脚 →
              </a>
            )
          )
        })}
      </section>
      <Timeline detail={detail} teams={teams} />
    </div>
  )
}
