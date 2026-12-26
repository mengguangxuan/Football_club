import { trainingLabel } from '@/ui/career/trainingLabel'
import { playerName } from '@/ui/career/players'
import { dateTime } from '@/ui/career/date'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import { advanceCalendar } from '@/layouts/advanceCalendar'
import { type TrainingPlanProps } from '@/pages/training/objects/TrainingPlanProps'

export function TrainingHistory({ at, games, sessions, team, roster, run, busy }: TrainingPlanProps) {
  const schedule = sessions
    .filter((value) => value.teamId === team)
    .sort((a, b) => a.startsAt.localeCompare(b.startsAt))
  const nextKickoff = games
    .filter((match) => 'Scheduled' in match.state && (match.home === team || match.away === team))
    .map((match) => match.kickoff)
    .sort()[0]
  const inMatch = games.some((match) => 'Playing' in match.state)
  return (
    <section className="panel">
      <PanelHeader title="训练记录" />
      <div className="space-y-2 px-5 pb-5">
        {schedule.length ? (
          schedule.map((session) => (
            <article key={session.id} className="rounded-xl border border-line bg-inset px-4 py-3.5">
              <div className="flex flex-wrap justify-between gap-2">
                <h3 className="font-semibold">{trainingLabel(session.content)}</h3>
                <span className={`text-sm ${'Completed' in session.state ? 'text-accent' : 'text-muted'}`}>
                  {'Completed' in session.state ? '已完成' : '待执行'}
                </span>
              </div>
              <p className="mt-1 text-sm text-muted">
                {dateTime(session.startsAt)} · {session.participants.length} 名球员
              </p>
              {'Scheduled' in session.state &&
                Date.parse(session.endsAt) > Date.parse(at.instant) &&
                !inMatch &&
                (!nextKickoff || Date.parse(session.endsAt) <= Date.parse(nextKickoff)) && (
                  <button
                    type="button"
                    className="secondary mt-3"
                    disabled={busy}
                    onClick={() =>
                      void run(
                        (send) => advanceCalendar(at, team, { until: session.endsAt }, send),
                        '已推进到训练结束。',
                      )
                    }
                  >
                    推进到训练结束
                  </button>
                )}
              {'Completed' in session.state && session.state.Completed.effects.length > 0 && (
                <p className="mt-2 text-sm text-accent">
                  {session.state.Completed.effects
                    .slice(0, 4)
                    .map(
                      (effect) =>
                        playerName(roster, effect.athleteId) +
                        ' ' +
                        effect.fitnessBefore +
                        ' → ' +
                        effect.fitnessAfter,
                    )
                    .join(' / ')}
                  {session.state.Completed.effects.length > 4 ? ' 等' : ''}
                </p>
              )}
            </article>
          ))
        ) : (
          <Empty>计划和已完成的训练将在这里显示。</Empty>
        )}
      </div>
    </section>
  )
}
