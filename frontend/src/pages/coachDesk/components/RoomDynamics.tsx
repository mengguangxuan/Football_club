import { useEffect, useState } from 'react'
import { GetAthleteActionsApi } from '../../../apis/football/GetAthleteActionsApi'
import type { CareerState } from '../../../apis/football/objects/career'
import type { AthleteActionKind, AthleteAction, RelationshipKind, RelationshipPerson } from '../../../apis/football/objects/dressingRoom'
import { dateTime, playerName } from '../functions/football'
import { PanelHeader } from './Visuals'

type Activity = { key: string; actions: AthleteAction[] | null }

function relationshipLabel(kind: RelationshipKind) {
  if ('Rivalry' in kind) {
    const topics = kind.Rivalry.focus.map(value => value === 'Possession' ? '球权' : '战术地位')
    return '竞争 · ' + topics.join('、')
  }
  if ('Following' in kind) return '跟从'
  return '对出场安排不满'
}

function actionLabel(kind: AthleteActionKind, name: (id: string) => string) {
  if ('LeaveTrainingEarly' in kind) return '提前离开训练'
  if ('RaisePlayingTimeConcern' in kind) return '向教练反映连续坐替补席而未登场'
  const { clock, teammate, chosenInstead } = kind.AvoidPassingTo
  return '第 ' + clock.minute + ' 分钟避开' + name(teammate) + '，选择传给' + name(chosenInstead)
}

export function RoomDynamics({ state, team, worldId, revision, roster }: {
  state: CareerState; team: string; worldId: string; revision: number; roster: Set<string>
}) {
  const [activity, setActivity] = useState<Activity>()
  const key = worldId + ':' + team + ':' + revision
  const name = (id: string) => playerName(state.athletes, id)
  const active = (person: RelationshipPerson) => 'Player' in person ? roster.has(person.Player.id) :
    state.appointments.some(appointment => appointment.coachId === person.Coach.id && appointment.teamId === team &&
      appointment.startsAt <= state.at && (!appointment.endsAt || appointment.endsAt > state.at))
  const personName = (person: RelationshipPerson) => 'Player' in person ? name(person.Player.id) :
    state.coaches.find(coach => coach.id === person.Coach.id)?.name ?? '教练'
  const personKey = (person: RelationshipPerson) => 'Player' in person ? 'player:' + person.Player.id : 'coach:' + person.Coach.id
  const relations = state.relationships.filter(edge => edge.teamId === team && active(edge.from) && active(edge.to))
  const actions = activity?.key === key ? activity.actions : undefined

  useEffect(() => {
    let active = true
    void new GetAthleteActionsApi({ worldId, teamId: team }).send().then(
      actions => { if (active) setActivity({ key, actions }) },
      () => { if (active) setActivity({ key, actions: null }) },
    )
    return () => { active = false }
  }, [key, team, worldId])

  return <section className="panel min-w-0">
    <PanelHeader title="更衣室动态" />
    <div className="grid gap-5 px-5 pb-5 md:grid-cols-2">
      <div>
        <h3 className="mb-2 text-sm font-semibold">当前关系</h3>
        {relations.length === 0 && <p className="text-sm text-muted">暂无已记录的队内关系。</p>}
        <ul className="max-h-56 space-y-2 overflow-y-auto text-sm">
          {relations.map(({ from, to, kind }) => {
            const label = relationshipLabel(kind)
            return <li className="flex flex-wrap items-center justify-between gap-x-3 rounded-lg bg-inset px-3 py-2"
              key={personKey(from) + ':' + personKey(to) + ':' + label}>
              <span>{personName(from)} <span aria-label="对">→</span> {personName(to)}</span>
              <span className="text-xs text-muted">{label}</span>
            </li>
          })}
        </ul>
      </div>
      <div>
        <h3 className="mb-2 text-sm font-semibold">近期球员行动</h3>
        {actions === undefined && <p className="text-sm text-muted">正在读取时间轴…</p>}
        {actions === null && <p className="text-sm text-muted">暂时无法读取时间轴。</p>}
        {actions?.length === 0 && <p className="text-sm text-muted">暂无已记录的球员行动。</p>}
        <ul className="max-h-56 space-y-2 overflow-y-auto text-sm">
          {actions?.map(({ athleteId, occurredAt, kind }, index) => <li
            className="rounded-lg bg-inset px-3 py-2" key={index}>
            <p>{name(athleteId)} · {actionLabel(kind, name)}</p>
            <time className="text-xs text-muted" dateTime={occurredAt}>{dateTime(occurredAt)}</time>
          </li>)}
        </ul>
      </div>
    </div>
  </section>
}
