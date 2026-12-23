import type { Coach } from '@/objects/squad/coach/Coach'
import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { AthleteAction } from '@/objects/dressingroom/athleteAction/AthleteAction'
import type { AthleteActionKind } from '@/objects/dressingroom/athleteAction/AthleteActionKind'
import type { CoachAppointment } from '@/objects/squad/coach/CoachAppointment'
import { GetAthleteActionsApi } from '@/apis/timeline/GetAthleteActionsApi'
import type { PublicStatementChannel } from '@/objects/dressingroom/athleteAction/PublicStatementChannel'
import type { PublicStatementStance } from '@/objects/dressingroom/athleteAction/PublicStatementStance'
import type { Relationship } from '@/objects/dressingroom/relationship/Relationship'
import type { RelationshipKind } from '@/objects/dressingroom/relationship/RelationshipKind'
import type { RelationshipPerson } from '@/objects/dressingroom/relationship/RelationshipPerson'
import type { RivalryFocus } from '@/objects/dressingroom/relationship/RivalryFocus'
import { playerName } from '@/ui/career/players'
import { dateTime } from '@/ui/career/date'
import { PanelHeader } from '@/ui/career/PanelHeader'

import { useEffect, useState } from 'react'

type Activity = { key: string; actions: AthleteAction[] | null }

const rivalryLabels: Record<RivalryFocus, string> = {
  Possession: '球权',
  TacticalRole: '战术地位',
  PlayingTime: '出场时间',
  SetPieceDuty: '定位球主罚权',
  Leadership: '队内领导地位',
}

const channelLabels: Record<PublicStatementChannel, string> = {
  PressConference: '新闻发布会',
  MediaInterview: '媒体采访',
  SocialMedia: '社交媒体',
  ClubStatement: '俱乐部渠道',
}

const stanceLabels: Record<PublicStatementStance, string> = {
  Criticism: '批评',
  Support: '支持',
  Apology: '道歉',
  Explanation: '解释',
  TransferIntent: '表达离队意向',
}

function relationshipLabel(kind: RelationshipKind, name: (id: string) => string) {
  if ('Rivalry' in kind) return '竞争 · ' + kind.Rivalry.focus.map((focus) => rivalryLabels[focus]).join('、')
  if ('Following' in kind) return '跟从'
  if ('PlayingTimeGrievance' in kind) return '对出场安排不满'
  if ('Trust' in kind) return '信任'
  if ('Distrust' in kind) return '不信任'
  if ('Mentorship' in kind) return '指导与提携'
  if ('PersonalConflict' in kind) return '个人冲突'
  if ('TacticalDisagreement' in kind) return '战术分歧'
  if ('DisciplinaryTension' in kind) return '纪律摩擦'
  return '认为对方偏袒' + name(kind.PerceivedFavoritism.favored)
}

function actionLabel(
  kind: AthleteActionKind,
  name: (id: string) => string,
  personName: (person: RelationshipPerson) => string,
) {
  if ('LeaveTrainingEarly' in kind) return '提前离开训练'
  if ('RaisePlayingTimeConcern' in kind) return '向教练反映连续坐替补席而未登场'
  if ('MissTraining' in kind) return '缺席训练'
  if ('RefuseTrainingDrill' in kind) return '拒绝参加训练项目'
  if ('RefuseSubstituteAppearance' in kind)
    return '第 ' + Math.floor(kind.RefuseSubstituteAppearance.clock.matchTimeMs / 60000) + ' 分钟拒绝替补上场'
  if ('ConfrontTeammate' in kind) return '在训练中与' + name(kind.ConfrontTeammate.teammate) + '发生争执'
  if ('RequestMeeting' in kind)
    return '请求与' + personName({ Coach: { id: kind.RequestMeeting.coachId } }) + '面谈'
  if ('AppealToBoard' in kind) return '向管理层申诉'
  if ('RequestTransfer' in kind) return '向俱乐部提交离队申请'
  if ('ApologizePrivately' in kind) return '私下向' + personName(kind.ApologizePrivately.to) + '道歉'
  if ('MediateDispute' in kind) {
    const { first, second } = kind.MediateDispute
    return '出面调解' + personName(first) + '与' + personName(second) + '的分歧'
  }
  if ('SpeakPublicly' in kind) {
    const { channel, stance, about } = kind.SpeakPublicly.statement
    return (
      channelLabels[channel] + ' · ' + stanceLabels[stance] + (about ? ' · 关于' + personName(about) : '')
    )
  }
  const { clock, teammate, chosenInstead } = kind.AvoidPassingTo
  return (
    '第 ' +
    Math.floor(clock.matchTimeMs / 60000) +
    ' 分钟避开' +
    name(teammate) +
    '，选择传给' +
    name(chosenInstead)
  )
}

export function RoomDynamics({
  athletes,
  coaches,
  relationships,
  coach,
  team,
  worldId,
  revision,
  roster,
}: {
  athletes: Athlete[]
  coaches: Coach[]
  relationships: Relationship[]
  coach: CoachAppointment | null
  team: string
  worldId: string
  revision: number
  roster: Set<string>
}) {
  const [activity, setActivity] = useState<Activity>()
  const [publicOnly, setPublicOnly] = useState(false)
  const key = worldId + ':' + team + ':' + revision + ':' + publicOnly
  const name = (id: string) => playerName(athletes, id)
  const active = (person: RelationshipPerson) =>
    'Player' in person ? roster.has(person.Player.id) : coach?.coachId === person.Coach.id
  const personName = (person: RelationshipPerson) =>
    'Player' in person
      ? name(person.Player.id)
      : (coaches.find((coach) => coach.id === person.Coach.id)?.name ?? '教练')
  const personKey = (person: RelationshipPerson) =>
    'Player' in person ? 'player:' + person.Player.id : 'coach:' + person.Coach.id
  const relations = relationships.filter(
    (edge) => edge.teamId === team && active(edge.from) && active(edge.to),
  )
  const actions = activity?.key === key ? activity.actions : undefined

  useEffect(() => {
    let active = true
    void new GetAthleteActionsApi({ worldId, teamId: team, publicOnly }).send().then(
      (actions) => {
        if (active) setActivity({ key, actions })
      },
      () => {
        if (active) setActivity({ key, actions: null })
      },
    )
    return () => {
      active = false
    }
  }, [key, publicOnly, team, worldId])

  return (
    <section className="panel min-w-0">
      <PanelHeader title="更衣室动态" />
      <div className="grid gap-5 px-5 pb-5 md:grid-cols-2">
        <div>
          <h3 className="mb-2 text-sm font-semibold">当前关系</h3>
          {relations.length === 0 && <p className="text-sm text-muted">暂无已记录的队内关系。</p>}
          <ul className="max-h-56 space-y-2 overflow-y-auto text-sm">
            {relations.map(({ from, to, kind }) => {
              const label = relationshipLabel(kind, name)
              return (
                <li
                  className="flex flex-wrap items-center justify-between gap-x-3 rounded-lg bg-inset px-3 py-2"
                  key={personKey(from) + ':' + personKey(to) + ':' + label}
                >
                  <span>
                    {personName(from)} <span aria-label="对">→</span> {personName(to)}
                  </span>
                  <span className="text-xs text-muted">{label}</span>
                </li>
              )
            })}
          </ul>
        </div>
        <div>
          <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
            <h3 className="text-sm font-semibold">近期球员行动</h3>
            <div className="flex gap-2" role="group" aria-label="球员行动筛选">
              <button
                type="button"
                className="secondary text-xs aria-pressed:border-accent/50 aria-pressed:text-accent"
                aria-pressed={!publicOnly}
                onClick={() => setPublicOnly(false)}
              >
                全部行动
              </button>
              <button
                type="button"
                className="secondary text-xs aria-pressed:border-accent/50 aria-pressed:text-accent"
                aria-pressed={publicOnly}
                onClick={() => setPublicOnly(true)}
              >
                公开发言
              </button>
            </div>
          </div>
          {actions === undefined && <p className="text-sm text-muted">正在读取时间轴…</p>}
          {actions === null && <p className="text-sm text-muted">暂时无法读取时间轴。</p>}
          {actions?.length === 0 && (
            <p className="text-sm text-muted">{publicOnly ? '暂无公开发言。' : '暂无已记录的球员行动。'}</p>
          )}
          <ul className="max-h-56 space-y-2 overflow-y-auto text-sm">
            {actions?.map(({ athleteId, occurredAt, kind }, index) => (
              <li className="rounded-lg bg-inset px-3 py-2" key={index}>
                <p>
                  {name(athleteId)} · {actionLabel(kind, name, personName)}
                </p>
                {'SpeakPublicly' in kind && (
                  <blockquote className="my-2 whitespace-pre-wrap border-l-2 border-accent/50 pl-2 text-slate-200">
                    {kind.SpeakPublicly.statement.text}
                  </blockquote>
                )}
                <time className="text-xs text-muted" dateTime={occurredAt}>
                  {dateTime(occurredAt)}
                </time>
              </li>
            ))}
          </ul>
        </div>
      </div>
    </section>
  )
}
