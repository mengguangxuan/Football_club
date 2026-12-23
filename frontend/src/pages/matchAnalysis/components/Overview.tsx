import { Comparison } from './Comparison'
import { GoalMap } from './GoalMap'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { Team } from '@/objects/squad/team/Team'
import { type Review } from '../functions/readReport'
import { consequences } from '../functions/metrics'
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
  const { sides } = review
  return (
    <div className="grid items-start gap-4 lg:grid-cols-2">
      {review.goals.length > 0 && (
        <div className="lg:col-span-2">
          <GoalMap key={review.report.matchId} review={review} detail={detail} />
        </div>
      )}
      <section className="panel p-5">
        <Comparison review={review} teams={teams} />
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
