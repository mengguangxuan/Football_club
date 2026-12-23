import { trainingLabel } from '@/ui/career/trainingLabel'
import { Crest } from '@/ui/club/Crest'
import { dateTime } from '@/ui/career/date'
import { teamName, played } from '@/ui/career/matches'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import { type OverviewProps } from '@/pages/coachDesk/objects/OverviewProps'

export function Upcoming({
  games,
  navigate,
  team,
  teams,
  training,
}: Pick<OverviewProps, 'games' | 'navigate' | 'team' | 'teams' | 'training'>) {
  const upcoming = games.filter((match) => !played(match))
  const session = training.find((item) => item.teamId === team && 'Scheduled' in item.state)
  return (
    <div className="grid gap-5 lg:grid-cols-2">
      <section className="panel">
        <PanelHeader
          title="近期赛程"
          action={
            <button className="secondary" onClick={() => navigate('match')}>
              比赛中心
            </button>
          }
        />
        <div className="space-y-2 px-5 pb-5">
          {upcoming.slice(0, 3).map((match) => {
            const opponent = match.home === team ? match.away : match.home
            return (
              <div key={match.id} className="flex items-center gap-3 rounded-lg bg-inset px-3 py-2.5">
                <Crest id={opponent} size="sm" />
                <span className="flex-1 text-sm font-semibold">{teamName(teams, opponent)}</span>
                <span className="text-sm text-muted">
                  {dateTime(match.kickoff)} · {match.home === team ? '主' : '客'}
                </span>
              </div>
            )
          })}
          {upcoming.length === 0 && <Empty>本赛季暂无后续赛程。</Empty>}
        </div>
      </section>
      <section className="panel">
        <PanelHeader
          title="下一次训练"
          action={
            <button className="secondary" onClick={() => navigate('training')}>
              训练日程
            </button>
          }
        />
        <div className="px-5 pb-5">
          {session ? (
            <div className="rounded-xl bg-inset p-4">
              <div className="font-bold">{trainingLabel(session.content)}</div>
              <div className="mt-1 text-sm text-muted">
                {dateTime(session.startsAt)} · {session.participants.length} 人
              </div>
            </div>
          ) : (
            <Empty>还没有待完成的训练。</Empty>
          )}
        </div>
      </section>
    </div>
  )
}
