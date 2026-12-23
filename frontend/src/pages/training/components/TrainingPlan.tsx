import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { ReadAt } from '@/objects/timeline/ReadAt'
import { ScheduleTrainingApi } from '@/apis/training/ScheduleTrainingApi'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import type { TrainingContent } from '@/objects/training/training/TrainingContent'
import type { TrainingSession } from '@/objects/training/training/TrainingSession'
import { trainingLabel } from '@/ui/career/trainingLabel'
import { playerName } from '@/ui/career/players'
import { dateTime } from '@/ui/career/date'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import { advanceCalendar } from '@/layouts/advanceCalendar'
import type { Run } from '@/layouts/useWorldWrite'
import { useState } from 'react'
type Exercise = TrainingContent extends infer C
  ? C extends { Foundation: { exercise: infer E } } | { Tactical: { exercise: infer E } }
    ? E
    : never
  : never

const localInput = (date: string, hours = 0) =>
  new Date(new Date(date).getTime() + (hours + 8) * 3600000).toISOString().slice(0, 16)

export function TrainingPlan({
  at,
  games,
  sessions,
  team,
  roster,
  tactic,
  run,
  busy,
}: {
  at: ReadAt
  games: Match[]
  sessions: TrainingSession[]
  team: string
  roster: Athlete[]
  tactic?: Tactic
  run: Run
  busy: boolean
}) {
  const [exercise, setExercise] = useState<Exercise>('Recovery')
  const [startsAt, setStartsAt] = useState('')
  const [endsAt, setEndsAt] = useState('')
  const [participants, setParticipants] = useState<string[]>([])
  const [slots, setSlots] = useState<string[]>([])
  const from = startsAt || localInput(at.instant, 3)
  const to = endsAt || localInput(at.instant, 4)
  const schedule = sessions
    .filter((value) => value.teamId === team)
    .sort((a, b) => a.startsAt.localeCompare(b.startsAt))
  const tactical = exercise === 'BuildUp' || exercise === 'Overlap' || exercise === 'CoverTransition'
  const validParticipants = participants.filter((id) => roster.some((player) => player.id === id))
  const validSlots = slots.filter((id) => tactic?.formation.slots.some((slot) => slot.id === id))
  const valid =
    from &&
    to &&
    from >= localInput(at.instant) &&
    from < to &&
    validParticipants.length > 0 &&
    (!tactical || (!!tactic && validSlots.length > 0))
  const nextKickoff = games
    .filter((match) => 'Scheduled' in match.state && (match.home === team || match.away === team))
    .map((match) => match.kickoff)
    .sort()[0]
  const inMatch = games.some((match) => 'Playing' in match.state)

  async function scheduleTraining() {
    if (!valid) return
    const content: TrainingContent =
      tactical && tactic
        ? { Tactical: { exercise, tacticId: tactic.id, version: tactic.version, slots: validSlots } }
        : { Foundation: { exercise: exercise as 'Recovery' | 'Conditioning' | 'Technique' } }
    const accepted = await run(
      (send) =>
        send(
          (write) =>
            new ScheduleTrainingApi({
              write,
              trainingId: crypto.randomUUID(),
              teamId: team,
              startsAt: new Date(from + '+08:00').toISOString(),
              endsAt: new Date(to + '+08:00').toISOString(),
              content,
              participants: validParticipants,
            }),
        ),
      '训练已排入日程。',
    )
    if (accepted) {
      setParticipants([])
      setSlots([])
    }
  }

  return (
    <div className="grid items-start gap-5 xl:grid-cols-2">
      <section className="panel">
        <PanelHeader title="安排训练" description="日程采用上海时间。推进日历后结算到期的训练。" />
        <form
          className="space-y-4 px-5 pb-5"
          onSubmit={(event) => {
            event.preventDefault()
            void scheduleTraining()
          }}
        >
          <label className="space-y-1 text-sm text-muted">
            <span>训练内容</span>
            <select
              className="field"
              value={exercise}
              onChange={(event) => setExercise(event.target.value as Exercise)}
            >
              <optgroup label="基础训练">
                <option value="Recovery">恢复训练</option>
                <option value="Conditioning">体能训练</option>
                <option value="Technique">技术训练</option>
              </optgroup>
              <optgroup label="战术适配" disabled={!tactic}>
                <option value="BuildUp">后场出球</option>
                <option value="Overlap">边路套上</option>
                <option value="CoverTransition">丢球后补位</option>
              </optgroup>
            </select>
          </label>
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="space-y-1 text-sm text-muted">
              开始
              <input
                className="field"
                type="datetime-local"
                required
                min={localInput(at.instant)}
                value={from}
                onChange={(event) => setStartsAt(event.target.value)}
              />
            </label>
            <label className="space-y-1 text-sm text-muted">
              结束
              <input
                className="field"
                type="datetime-local"
                required
                min={from}
                value={to}
                onChange={(event) => setEndsAt(event.target.value)}
              />
            </label>
          </div>
          <fieldset className="space-y-2">
            <legend className="mb-2 text-sm text-muted">参与球员</legend>
            <button
              className="secondary"
              type="button"
              onClick={() =>
                setParticipants(
                  validParticipants.length === roster.length ? [] : roster.map((player) => player.id),
                )
              }
            >
              {validParticipants.length === roster.length && roster.length > 0 ? '清除选择' : '全选球员'}
            </button>
            <div className="grid grid-cols-2 gap-1.5 sm:grid-cols-3">
              {roster.map((player) => (
                <label
                  className="flex cursor-pointer items-center gap-2 rounded-lg border border-line bg-inset px-2.5 py-2 text-sm"
                  key={player.id}
                >
                  <input
                    className="accent-accent"
                    type="checkbox"
                    checked={participants.includes(player.id)}
                    onChange={(event) =>
                      setParticipants((previous) =>
                        event.target.checked
                          ? [...previous, player.id]
                          : previous.filter((id) => id !== player.id),
                      )
                    }
                  />
                  {player.profile.name}
                </label>
              ))}
            </div>
          </fieldset>
          {tactical && tactic && (
            <fieldset className="space-y-2">
              <legend className="mb-2 text-sm text-muted">演练槽位 · V{tactic.version}</legend>
              <div className="flex flex-wrap gap-2">
                {tactic.formation.slots.map((slot) => (
                  <label
                    className="flex items-center gap-2 rounded-lg bg-inset px-2.5 py-2 text-sm"
                    key={slot.id}
                  >
                    <input
                      type="checkbox"
                      className="accent-accent"
                      checked={slots.includes(slot.id)}
                      onChange={(event) =>
                        setSlots((previous) =>
                          event.target.checked
                            ? [...previous, slot.id]
                            : previous.filter((id) => id !== slot.id),
                        )
                      }
                    />
                    {slot.id}
                  </label>
                ))}
              </div>
            </fieldset>
          )}
          <button className="primary" disabled={busy || !valid}>
            加入训练日程
          </button>
        </form>
      </section>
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
                          (send) => advanceCalendar(at, team, session.endsAt, send),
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
    </div>
  )
}
